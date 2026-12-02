package com.intertion.diancai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 调视觉模型识别菜单图片。接口是 OpenAI 兼容格式，
 * 智谱 GLM-4V、通义千问 VL、OpenAI、各种中转都能直接用，改 application.yml 里的三项配置即可。
 */
@Service
public class VisionService {

    private static final Logger log = LoggerFactory.getLogger(VisionService.class);

    // 估算用单价，元/百万 tokens。换模型想算准就改这两个数
    private static final double IN_PRICE = 0.8;
    private static final double OUT_PRICE = 2.8;

    private static final String PROMPT =
            "这是一张菜单或菜牌的照片。请把上面能看清的菜品名称全部识别出来，分成荤菜和素菜两组。\n" +
            "只输出 JSON，不要任何解释、不要 markdown 代码块，格式严格为：\n" +
            "{\"meat\":[\"菜名1\",\"菜名2\"],\"veg\":[\"菜名3\"]}\n" +
            "看不清的、价格、店名、广告语都不要，只留菜名。";

    private final RestTemplate http = new RestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${ai.vision.url:}")
    private String url;

    @Value("${ai.vision.key:}")
    private String key;

    @Value("${ai.vision.model:}")
    private String model;

    public boolean configured() {
        return notBlank(url) && notBlank(key) && notBlank(model);
    }

    /** 返回 {meat:[...], veg:[...]}，识别不出来的那一组给空数组 */
    public Map<String, Object> recognize(byte[] bytes, String contentType) throws Exception {
        if (!configured()) {
            throw new IllegalStateException(
                    "还没配置视觉模型。在 application.yml 里填上 ai.vision 的 url / key / model");
        }

        String mime = (contentType == null || !contentType.startsWith("image/")) ? "image/jpeg" : contentType;
        String dataUrl = "data:" + mime + ";base64,"
                + Base64.getEncoder().encodeToString(bytes);

        Map<String, Object> imagePart = new LinkedHashMap<String, Object>();
        imagePart.put("type", "image_url");
        Map<String, Object> imageUrl = new LinkedHashMap<String, Object>();
        imageUrl.put("url", dataUrl);
        imagePart.put("image_url", imageUrl);

        Map<String, Object> textPart = new LinkedHashMap<String, Object>();
        textPart.put("type", "text");
        textPart.put("text", PROMPT);

        List<Map<String, Object>> content = new ArrayList<Map<String, Object>>();
        content.add(textPart);
        content.add(imagePart);

        Map<String, Object> message = new LinkedHashMap<String, Object>();
        message.put("role", "user");
        message.put("content", content);

        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", model);
        body.put("messages", Collections.singletonList(message));
        body.put("temperature", 0.1);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(key);

        log.info("识别菜单图片，{} 字节，模型 {}", bytes.length, model);
        ResponseEntity<String> resp = http.postForEntity(url, new HttpEntity<Object>(body, headers), String.class);
        String raw = resp.getBody();
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalStateException("模型没有返回内容");
        }

        return parse(raw);
    }

    private Map<String, Object> parse(String raw) throws Exception {
        JsonNode root = mapper.readTree(raw);
        JsonNode choices = root.get("choices");
        if (choices == null || !choices.isArray() || choices.size() == 0) {
            // 有些网关把错误放在 error 里
            JsonNode err = root.get("error");
            String msg = err != null ? err.toString() : raw.substring(0, Math.min(300, raw.length()));
            throw new IllegalStateException("模型返回异常：" + msg);
        }
        String text = choices.get(0).path("message").path("content").asText("");
        String json = extractJson(text);
        if (json == null) {
            throw new IllegalStateException("模型没按格式返回，原文：" + shorten(text));
        }

        JsonNode node = mapper.readTree(json);
        List<String> meat = names(node.get("meat"));
        List<String> veg = names(node.get("veg"));

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("meat", meat);
        out.put("veg", veg);
        out.put("raw", shorten(text));

        // 用量：日志里打一份，也返回给前端显示
        JsonNode usage = root.get("usage");
        if (usage != null) {
            int inTok = usage.path("prompt_tokens").asInt();
            int outTok = usage.path("completion_tokens").asInt();
            int total = usage.path("total_tokens").asInt(inTok + outTok);
            double cost = inTok * IN_PRICE / 1000000d + outTok * OUT_PRICE / 1000000d;

            Map<String, Object> u = new LinkedHashMap<String, Object>();
            u.put("input", inTok);
            u.put("output", outTok);
            u.put("total", total);
            u.put("cost", Math.round(cost * 100000d) / 100000d);
            out.put("usage", u);

            log.info("识别完成：输入 {} / 输出 {} tokens，本次约 {} 元（按 {} 单价估算）",
                    inTok, outTok, String.format("%.4f", cost), model);
        }
        return out;
    }

    /** 模型偶尔会包一层 ```json，抠出最外层的大括号 */
    private static String extractJson(String text) {
        if (text == null) {
            return null;
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        return text.substring(start, end + 1);
    }

    private static List<String> names(JsonNode arr) {
        List<String> out = new ArrayList<String>();
        if (arr == null || !arr.isArray()) {
            return out;
        }
        for (JsonNode n : arr) {
            String s = n.asText("").trim();
            if (!s.isEmpty() && s.length() <= 60 && !out.contains(s)) {
                out.add(s);
            }
        }
        return out;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private static String shorten(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}

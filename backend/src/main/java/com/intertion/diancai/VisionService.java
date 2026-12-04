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
 * 调视觉模型。接口是 OpenAI 兼容格式，
 * 智谱、通义千问 VL、OpenAI、各种中转都能直接用，改 application.yml 里的三项配置即可。
 *
 * 两种用途：
 *   1. 认菜单照片里的菜名（recognize）
 *   2. 认老板发来的价格照片里的金额（recognizePrices）
 */
@Service
public class VisionService {

    private static final Logger log = LoggerFactory.getLogger(VisionService.class);

    // 估算用单价，元/百万 tokens。换模型想算准就改这两个数
    private static final double IN_PRICE = 0.8;
    private static final double OUT_PRICE = 2.8;

    private static final String MENU_PROMPT =
            "这是一张菜单或菜牌的照片。请把上面能看清的菜品名称全部识别出来，分成荤菜和素菜两组。\n" +
            "只输出 JSON，不要任何解释、不要 markdown 代码块，格式严格为：\n" +
            "{\"meat\":[\"菜名1\",\"菜名2\"],\"veg\":[\"菜名3\"]}\n" +
            "看不清的、价格、店名、广告语都不要，只留菜名。";

    private static final String PRICE_PROMPT =
            "这是一张价格表或者手写的报价单照片。图片里按顺序列出了一组金额（每行一个数字，可能带￥或“元”）。\n" +
            "请按图片中从上到下、从左到右的顺序，把所有金额原样提取出来。\n" +
            "只输出 JSON，不要任何解释、不要 markdown 代码块，格式严格为：\n" +
            "{\"prices\":[23,45,12.5]}\n" +
            "只提取数字，不要序号、不要菜名。看不清的那一项直接跳过，不要编造。";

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

    /* ---------------- 对外两种识别 ---------------- */

    /** 返回 {meat:[...], veg:[...]}，识别不出来的那一组给空数组 */
    public Map<String, Object> recognize(byte[] bytes, String contentType) throws Exception {
        Map<String, Object> res = call(MENU_PROMPT, bytes, contentType);
        String text = (String) res.get("text");
        JsonNode node = mapper.readTree(requireJson(text, "{}"));

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("meat", names(node.get("meat")));
        out.put("veg", names(node.get("veg")));
        out.put("raw", shorten(text));
        out.put("usage", res.get("usage"));
        return out;
    }

    /** 返回 {prices:[23.0, 45.0], raw, usage}，按图片里的先后顺序 */
    public Map<String, Object> recognizePrices(byte[] bytes, String contentType) throws Exception {
        Map<String, Object> res = call(PRICE_PROMPT, bytes, contentType);
        String text = (String) res.get("text");
        JsonNode node = mapper.readTree(requireJson(text, "{\"prices\":[]}"));

        List<Double> prices = new ArrayList<Double>();
        JsonNode arr = node.get("prices");
        if (arr != null && arr.isArray()) {
            for (JsonNode n : arr) {
                double v;
                if (n.isNumber()) {
                    v = n.asDouble();
                } else {
                    // 有些模型会返回 "45元" 这种，抠出数字
                    String s = n.asText("").replaceAll("[^0-9.]", "");
                    if (s.isEmpty()) {
                        continue;
                    }
                    try {
                        v = Double.parseDouble(s);
                    } catch (NumberFormatException e) {
                        continue;
                    }
                }
                prices.add(Double.valueOf(Math.round(v * 100d) / 100d));
            }
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("prices", prices);
        out.put("raw", shorten(text));
        out.put("usage", res.get("usage"));
        return out;
    }

    /* ---------------- 内部：调一次模型 ---------------- */

    private Map<String, Object> call(String prompt, byte[] bytes, String contentType) throws Exception {
        if (!configured()) {
            throw new IllegalStateException(
                    "还没配置视觉模型。在 application.yml 里填上 ai.vision 的 url / key / model");
        }

        String mime = (contentType == null || !contentType.startsWith("image/")) ? "image/jpeg" : contentType;
        String dataUrl = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);

        Map<String, Object> imagePart = new LinkedHashMap<String, Object>();
        imagePart.put("type", "image_url");
        Map<String, Object> imageUrl = new LinkedHashMap<String, Object>();
        imageUrl.put("url", dataUrl);
        imagePart.put("image_url", imageUrl);

        Map<String, Object> textPart = new LinkedHashMap<String, Object>();
        textPart.put("type", "text");
        textPart.put("text", prompt);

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

        log.info("调模型识别图片，{} 字节，模型 {}", bytes.length, model);
        ResponseEntity<String> resp = http.postForEntity(url, new HttpEntity<Object>(body, headers), String.class);
        String raw = resp.getBody();
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalStateException("模型没有返回内容");
        }

        JsonNode root = mapper.readTree(raw);
        JsonNode choices = root.get("choices");
        if (choices == null || !choices.isArray() || choices.size() == 0) {
            JsonNode err = root.get("error");
            String msg = err != null ? err.toString() : raw.substring(0, Math.min(300, raw.length()));
            throw new IllegalStateException("模型返回异常：" + msg);
        }

        String text = choices.get(0).path("message").path("content").asText("");

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("text", text);
        out.put("usage", usageOf(root));
        return out;
    }

    private Map<String, Object> usageOf(JsonNode root) {
        JsonNode usage = root.get("usage");
        if (usage == null) {
            return null;
        }
        int inTok = usage.path("prompt_tokens").asInt();
        int outTok = usage.path("completion_tokens").asInt();
        int total = usage.path("total_tokens").asInt(inTok + outTok);
        double cost = inTok * IN_PRICE / 1000000d + outTok * OUT_PRICE / 1000000d;

        Map<String, Object> u = new LinkedHashMap<String, Object>();
        u.put("input", inTok);
        u.put("output", outTok);
        u.put("total", total);
        u.put("cost", Math.round(cost * 100000d) / 100000d);

        log.info("识别完成：输入 {} / 输出 {} tokens，本次约 {} 元（按 {} 单价估算）",
                inTok, outTok, String.format("%.4f", cost), model);
        return u;
    }

    /** 模型会包一层 ```json，抠出最外层大括号；抠不出来就用兜底 JSON */
    private static String requireJson(String text, String fallback) {
        if (text == null) {
            return fallback;
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return fallback;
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

package com.intertion.diancai;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class BoardController {

    private final BoardDao dao;
    private final VisionService vision;

    public BoardController(BoardDao dao, VisionService vision) {
        this.dao = dao;
        this.vision = vision;
    }

    /** 整天数据：菜单 + 人员 + 各自填的内容 */
    @GetMapping("/board")
    public Map<String, Object> board(@RequestParam("day") String day, HttpServletRequest req) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("day", day);
        String theDay = checkDay(day);
        out.put("day", theDay);
        out.put("meat", dao.menu("meat", theDay));
        out.put("veg", dao.menu("veg", theDay));
        out.put("people", dao.people(day, currentUserId(req)));
        out.put("closed", dao.isClosed(theDay));
        return out;
    }

    @PostMapping("/menu")
    public Map<String, Object> addMenu(@RequestBody Map<String, String> body, HttpServletRequest req) {
        requireAdmin(req, "只有管理员能改菜单");
        String day = checkDay(body.get("day"));
        String type = body.get("type");
        if (!"meat".equals(type) && !"veg".equals(type)) {
            throw new IllegalArgumentException("菜品类型只能是 meat 或 veg");
        }
        String name = cut(body.get("name"), 60);
        if (name.isEmpty()) {
            throw new IllegalArgumentException("菜名不能为空");
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("id", dao.addMenu(type, name, day));
        out.put("name", name);
        return out;
    }

    @DeleteMapping("/menu/{id}")
    public Map<String, Object> deleteMenu(@PathVariable("id") long id, HttpServletRequest req) {
        requireAdmin(req, "只有管理员能改菜单");
        dao.deleteMenu(id);
        return ok();
    }

    @PostMapping("/person")
    public Map<String, Object> addSeat(@RequestParam("day") String day,
                                       @RequestParam(value = "once", required = false, defaultValue = "1") String once,
                                       HttpServletRequest req) {
        String theDay = checkDay(day);
        Map<String, Object> me = currentUser(req);
        String name = cut(str(me.get("username")), 40);
        String id = dao.addSeat(theDay, String.valueOf(me.get("id")), name, !"0".equals(once));

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("id", id);
        out.put("name", name);
        return out;
    }

    @DeleteMapping("/person/{id}")
    public Map<String, Object> deleteSeat(@PathVariable("id") String id, HttpServletRequest req) {
        Map<String, Object> seat = dao.findSeat(id);
        if (seat == null) {
            throw new IllegalArgumentException("这一行已经没了");
        }
        if (!String.valueOf(seat.get("user_id")).equals(currentUserId(req))) {
            throw new IllegalStateException("只能删自己那一行");
        }
        dao.deleteSeat(id);
        return ok();
    }

    /** 截止今天的点餐（管理员） */
    /**
     /** 上传老板发的价格照片，识别出一串金额（按图片顺序） */
     @PostMapping("/recognize/prices")
     public Map<String, Object> recognizePrices(@RequestParam("file") MultipartFile file,
                                                HttpServletRequest req) throws Exception {
         requireAdmin(req, "只有管理员能识别价格");
         if (file == null || file.isEmpty()) {
             throw new IllegalArgumentException("没收到图片");
         }
         if (file.getSize() > 8L * 1024 * 1024) {
             throw new IllegalArgumentException("图片超过 8MB");
         }
         Map<String, Object> out = vision.recognizePrices(file.getBytes(), file.getContentType());
         out.put("enabled", Boolean.valueOf(true));
         return out;
     }

     /** 把识别出来的价格按行顺序填上去（截止了也能填，老板报价通常晚于截止） */
     @PostMapping("/price/apply")
     public Map<String, Object> applyPrices(@RequestParam("day") String day,
                                            @RequestBody Map<String, Object> body,
                                            HttpServletRequest req) {
         requireAdmin(req, "只有管理员能改价格");
         String theDay = checkDay(day);

         List<Double> prices = new ArrayList<Double>();
         Object raw = body.get("prices");
         if (raw instanceof List) {
             for (Object o : (List<?>) raw) {
                 if (o instanceof Number) {
                     prices.add(Double.valueOf(((Number) o).doubleValue()));
                 } else if (o != null) {
                     try {
                         prices.add(Double.valueOf(Double.parseDouble(String.valueOf(o).trim())));
                     } catch (NumberFormatException ignored) {
                         prices.add(Double.valueOf(0d));
                     }
                 }
             }
         }
         if (prices.isEmpty()) {
             throw new IllegalArgumentException("没有可填的价格");
         }

         int applied = dao.applyPrices(theDay, prices);
         Map<String, Object> out = new LinkedHashMap<String, Object>();
         out.put("applied", Integer.valueOf(applied));
         out.put("received", Integer.valueOf(prices.size()));
         return out;
     }

     /** 截止 / 取消截止（管理员）。
     * closed=true 截止，closed=false 取消。
     */
    @PostMapping("/day/close")
    public Map<String, Object> closeDay(@RequestParam("day") String day,
                                        @RequestParam(value = "closed", required = false, defaultValue = "true") String closed,
                                        HttpServletRequest req) {
        String theDay = checkDay(day);
        requireAdmin(req, "只有管理员能截止点餐");
        Map<String, Object> me = currentUser(req);
        boolean wantClosed = !"false".equalsIgnoreCase(closed);
        if (wantClosed) {
            dao.closeDay(theDay, cut(str(me.get("username")), 40));
        } else {
            dao.openDay(theDay);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("day", theDay);
        out.put("closed", wantClosed);
        return out;
    }

    /** 统计：每人总共吃了多少、每天总共多少 */
    @GetMapping("/stats")
    public Map<String, Object> stats(@RequestParam(value = "days", required = false, defaultValue = "30") int days) {
        int d = days <= 0 ? 30 : Math.min(days, 3650);
        String from = java.time.LocalDate.now().minusDays(d).toString();

        List<Map<String, Object>> people = dao.statsByPerson(from);
        List<Map<String, Object>> byDay = dao.statsByDay(from);

        double grand = 0;
        for (Map<String, Object> row : people) {
            Object t = row.get("total");
            grand += (t instanceof Number) ? ((Number) t).doubleValue() : 0d;
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("from", from);
        out.put("people", people);
        out.put("days", byDay);
        Map<String, Object> g = new LinkedHashMap<String, Object>();
        g.put("total", Double.valueOf(Math.round(grand * 100d) / 100d));
        g.put("people", Integer.valueOf(people.size()));
        g.put("days", Integer.valueOf(byDay.size()));
        out.put("grand", g);
        return out;
    }

    /** 历史点单：按姓名查，days 是往前查多少天 */
    @GetMapping("/history")
    public Map<String, Object> history(@RequestParam(value = "name", required = false, defaultValue = "") String name,
                                       @RequestParam(value = "days", required = false, defaultValue = "60") int days) {
        int d = days <= 0 ? 60 : Math.min(days, 3650);
        String from = java.time.LocalDate.now().minusDays(d).toString();
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("from", from);
        out.put("rows", dao.history(name, from));
        out.put("names", dao.historyNames());
        return out;
    }

    @PutMapping("/order")
    public Map<String, Object> saveOrder(@RequestBody Map<String, Object> body, HttpServletRequest req) {
        String day = checkDay(str(body.get("day")));
        String personId = str(body.get("personId"));
        if (personId.isEmpty()) {
            throw new IllegalArgumentException("缺少 personId");
        }
        // personId 是座位 id，要查出来看这一行属于谁
        Map<String, Object> seat = dao.findSeat(personId);
        if (seat == null) {
            throw new IllegalArgumentException("这一行已经没了");
        }
        if (!currentUserId(req).equals(String.valueOf(seat.get("user_id")))) {
            throw new IllegalStateException("只能改自己那一行");
        }
        if (dao.isClosed(day)) {
            throw new IllegalStateException("今天已经截止点餐了，改不了");
        }
        String content = cut(str(body.get("content")), 600);
        // 一份最多 4 道菜，前端挡了这里再挡一次
        if (countDishes(content) > 4) {
            throw new IllegalArgumentException("一份最多点 4 道菜");
        }
        boolean confirmed = Boolean.TRUE.equals(body.get("confirmed"));
        dao.saveOrder(day, personId, content, confirmed, toPrice(body.get("price")));
        return ok();
    }

    /** 上传一张菜单照片，返回 {meat:[...], veg:[...]} */
    @PostMapping("/recognize")
    public Map<String, Object> recognize(@RequestParam("file") MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("没有收到图片");
        }
        if (file.getSize() > 8L * 1024 * 1024) {
            throw new IllegalArgumentException("图片太大了，控制在 8MB 以内");
        }
        String type = file.getContentType();
        if (type != null && !type.startsWith("image/")) {
            throw new IllegalArgumentException("只支持图片");
        }
        return vision.recognize(file.getBytes(), type);
    }

    /** 识别功能开没开，前端用来决定要不要显示按钮 */
    @GetMapping("/recognize/status")
    public Map<String, Object> recognizeStatus() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("enabled", vision.configured());
        return out;
    }

    /* ---------- 小工具 ---------- */

    @SuppressWarnings("unchecked")
    private static Map<String, Object> currentUser(HttpServletRequest req) {
        return (Map<String, Object>) req.getAttribute("currentUser");
    }

    /** 不是管理员就抛错（拦成 403） */
    private static void requireAdmin(HttpServletRequest req, String msg) {
        Map<String, Object> me = currentUser(req);
        if (me == null || !"admin".equals(String.valueOf(me.get("role")))) {
            throw new IllegalStateException(msg);
        }
    }

    /** 数一份里点了几道菜（顿号/逗号/分号/斜杠分隔） */
    private static int countDishes(String content) {
        if (content == null || content.trim().isEmpty()) {
            return 0;
        }
        int n = 0;
        for (String s : content.split("[、,，;；/]")) {
            if (!s.trim().isEmpty()) {
                n++;
            }
        }
        return n;
    }

    private static String currentUserId(HttpServletRequest req) {
        Map<String, Object> me = currentUser(req);
        return me == null ? null : String.valueOf(me.get("id"));
    }

    private static String checkDay(String day) {
        if (day == null || !day.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new IllegalArgumentException("日期格式应为 yyyy-MM-dd");
        }
        // 只能看今天和以前，未来的日子不让碰
        if (day.compareTo(java.time.LocalDate.now().toString()) > 0) {
            throw new IllegalArgumentException("还没到的日子选不了");
        }
        return day;
    }

    /** 价格：接受数字或数字字符串，负数归零，乱七八糟的当 0 */
    private static double toPrice(Object o) {
        if (o == null) {
            return 0d;
        }
        if (o instanceof Number) {
            double v = ((Number) o).doubleValue();
            return v > 0 ? v : 0d;
        }
        try {
            double v = Double.parseDouble(String.valueOf(o).trim());
            return v > 0 ? v : 0d;
        } catch (NumberFormatException e) {
            return 0d;
        }
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static String cut(String s, int max) {
        String v = s == null ? "" : s.trim();
        return v.length() > max ? v.substring(0, max) : v;
    }

    private static Map<String, Object> ok() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("ok", true);
        return m;
    }
}

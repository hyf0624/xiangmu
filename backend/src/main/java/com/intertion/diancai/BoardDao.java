package com.intertion.diancai;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class BoardDao {

    private final JdbcTemplate jdbc;

    public BoardDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /* ---------- 菜单 ---------- */

    /** 某天的菜单，按 type 分。这天没录过就是空的，不从别的日期借 */
    public List<Map<String, Object>> menu(String type, String day) {
        return jdbc.queryForList(
                "select id, name from dc_menu where biz_day = ? and type = ? order by sort_no, id",
                day, type);
    }

    public Long addMenu(String type, String name, String day) {
        List<Long> ids = jdbc.queryForList(
                "select id from dc_menu where biz_day = ? and type = ? and name = ?",
                Long.class, day, type, name);
        if (!ids.isEmpty()) {
            return ids.get(0);
        }
        Integer max = jdbc.queryForObject(
                "select coalesce(max(sort_no), 0) from dc_menu where biz_day = ? and type = ?",
                Integer.class, day, type);
        jdbc.update("insert into dc_menu (biz_day, type, name, sort_no) values (?, ?, ?, ?)",
                day, type, name, (max == null ? 0 : max) + 1);
        ids = jdbc.queryForList(
                "select id from dc_menu where biz_day = ? and type = ? and name = ?",
                Long.class, day, type, name);
        return ids.isEmpty() ? null : ids.get(0);
    }

    public void deleteMenu(long id) {
        jdbc.update("delete from dc_menu where id = ?", id);
    }

    /* ---------- 人员 ---------- */

    /** 当天在场的人。自己那几行排前面（可能点了两份），其余按落座顺序 */
    public List<Map<String, Object>> people(String day, String currentUserId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select p.id, p.name, p.user_id, "
                        + "coalesce(o.content, '') as content, "
                        + "coalesce(o.confirmed, 0) as confirmed, "
                        + "coalesce(o.price, 0) as price "
                        + "from dc_person p left join dc_order o "
                        + "  on o.person_id = p.id and o.biz_day = ? "
                        + "where p.biz_day = ? "
                        // 固定按加入顺序排，所有人看到的编号一致——谁第几号看的都是同一行
                        + "order by p.sort_no, p.id",
                day, day);

        for (Map<String, Object> row : rows) {
            Object c = row.get("confirmed");
            boolean on = (c instanceof Number) ? ((Number) c).intValue() != 0 : Boolean.TRUE.equals(c);
            row.put("confirmed", Boolean.valueOf(on));

            Object pv = row.get("price");
            double price = (pv instanceof Number) ? ((Number) pv).doubleValue() : 0d;
            row.put("price", Double.valueOf(price));

            row.put("mine", Boolean.valueOf(currentUserId != null
                    && currentUserId.equals(String.valueOf(row.get("user_id")))));
            row.remove("user_id");

            // 菜按菜单上的顺序排，不按打字/点选的先后
            row.put("content", sortByMenu((String) row.get("content")));
        }
        return rows;
    }

    /* ---------- 当天是否截止 ---------- */

    public boolean isClosed(String day) {
        List<Integer> v = jdbc.queryForList(
                "select closed from dc_day where biz_day = ?", Integer.class, day);
        return !v.isEmpty() && v.get(0) != null && v.get(0) != 0;
    }

    public void openDay(String day) {
        jdbc.update("delete from dc_day where biz_day = ?", day);
    }

    public void closeDay(String day, String byWho) {
        jdbc.update("insert into dc_day (biz_day, closed, closed_at, closed_by) values (?, 1, ?, ?) "
                        + "on conflict(biz_day) do update set closed = 1, closed_at = excluded.closed_at, "
                        + "closed_by = excluded.closed_by",
                day, java.time.LocalDateTime.now().withNano(0).toString(), byWho);
    }

    /**
     * 按列表顺序回填价格：第 1 个价格给第 1 行，第 2 个给第 2 行……
     * 多出来的价格忽略，不够的行保持原样。
     */
    public int applyPrices(String day, List<Double> prices) {
        List<Map<String, Object>> seats = jdbc.queryForList(
                "select id from dc_person where biz_day = ? order by sort_no, id", day);
        int n = Math.min(seats.size(), prices.size());
        for (int i = 0; i < n; i++) {
            Object pid = seats.get(i).get("id");
            Double p = prices.get(i);
            double v = (p == null || p < 0) ? 0d : p;
            int updated = jdbc.update(
                    "update dc_order set price = ? where biz_day = ? and person_id = ?",
                    v, day, pid);
            if (updated == 0) {
                // 这行还没点单，先补一条空记录，把价格放上
                jdbc.update("insert into dc_order (biz_day, person_id, content, price, confirmed) "
                        + "values (?, ?, '', ?, 0)", day, pid, v);
            }
        }
        return n;
    }

    /* ---------- 历史查询 ---------- */

    /**
     * 按姓名查过去的点单。name 传空就是所有人的。
     */
    public List<Map<String, Object>> history(String name, String fromDay) {
        String like = (name == null || name.trim().isEmpty()) ? "" : "%" + name.trim() + "%";
        return jdbc.queryForList(
                "select o.biz_day, p.name, o.content, o.price "
                        + "from dc_order o join dc_person p on p.id = o.person_id "
                        + "where o.biz_day >= ? and trim(coalesce(o.content, '')) <> '' "
                        + "  and (? = '' or p.name like ?) "
                        + "order by o.biz_day desc, p.sort_no, p.id",
                fromDay, like, like);
    }

    /* ---------- 统计 ---------- */

    /** 按人汇总：每个人点了多少天、总共多少钱 */
    public List<Map<String, Object>> statsByPerson(String fromDay) {
        return jdbc.queryForList(
                "select p.name as name, count(distinct o.biz_day) as days, "
                        + "       sum(coalesce(o.price, 0)) as total, count(*) as orders "
                        + "from dc_order o join dc_person p on p.id = o.person_id "
                        + "where o.biz_day >= ? and trim(coalesce(o.content, '')) <> '' "
                        + "  and coalesce(o.price, 0) > 0 "   // 没填价格的天不算
                        + "group by p.name order by total desc, p.name", fromDay);
    }

    /** 按天汇总：每天几个人、总共多少钱 */
    public List<Map<String, Object>> statsByDay(String fromDay) {
        return jdbc.queryForList(
                "select o.biz_day as day, count(*) as orders, "
                        + "       sum(coalesce(o.price, 0)) as total "
                        + "from dc_order o join dc_person p on p.id = o.person_id "
                        + "where o.biz_day >= ? and trim(coalesce(o.content, '')) <> '' "
                        + "  and coalesce(o.price, 0) > 0 "
                        + "group by o.biz_day order by o.biz_day desc", fromDay);
    }

    /** 某个日期里到底有哪些名字（给筛选下拉用） */
    public List<String> historyNames() {
        return jdbc.queryForList(
                "select distinct p.name from dc_person p "
                        + "join dc_order o on o.person_id = p.id "
                        + "where trim(coalesce(o.content, '')) <> '' order by p.name",
                String.class);
    }

    /** 菜单顺序：荤菜在前、素菜在后，组内按 sort_no。不在菜单里的排最后 */
    private Map<String, Integer> menuOrder() {
        Map<String, Integer> order = new java.util.HashMap<String, Integer>();
        List<Map<String, Object>> menu = jdbc.queryForList(
                "select name from dc_menu "
                        + "order by case when type = 'meat' then 0 else 1 end, sort_no, id");
        int i = 0;
        for (Map<String, Object> m : menu) {
            order.put(String.valueOf(m.get("name")), i++);
        }
        return order;
    }

    /** 把「蘑菇片、海带」这种按菜单顺序重排成「海带、蘑菇片」 */
    private String sortByMenu(String content) {
        if (content == null || content.trim().isEmpty()) {
            return "";
        }
        List<String> parts = new java.util.ArrayList<String>();
        for (String s : content.split("[、,，;；/]")) {
            String t = s.trim();
            if (!t.isEmpty() && !parts.contains(t)) {
                parts.add(t);
            }
        }
        final Map<String, Integer> order = menuOrder();
        java.util.Collections.sort(parts, new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                Integer ia = order.get(a);
                Integer ib = order.get(b);
                int va = ia == null ? Integer.MAX_VALUE : ia.intValue();
                int vb = ib == null ? Integer.MAX_VALUE : ib.intValue();
                return va - vb;
            }
        });
        return join(parts);
    }

    private static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) {
                sb.append('、');
            }
            sb.append(p);
        }
        return sb.toString();
    }

    /** 给自己在当天占个座。onceOnly=true 时已经有一行就不再重复 */
    public String addSeat(String day, String userId, String name, boolean onceOnly) {
        if (onceOnly) {
            List<Map<String, Object>> has = jdbc.queryForList(
                    "select id from dc_person where biz_day = ? and user_id = ? order by sort_no, id limit 1",
                    day, userId);
            if (!has.isEmpty()) {
                return String.valueOf(has.get(0).get("id"));
            }
        }
        String id = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Integer max = jdbc.queryForObject(
                "select coalesce(max(sort_no), 0) from dc_person where biz_day = ?", Integer.class, day);
        jdbc.update("insert into dc_person (id, biz_day, user_id, name, sort_no) values (?, ?, ?, ?, ?)",
                id, day, userId, name, (max == null ? 0 : max) + 1);
        return id;
    }

    public Map<String, Object> findSeat(String id) {
        List<Map<String, Object>> rs = jdbc.queryForList(
                "select id, biz_day, user_id, name, sort_no from dc_person where id = ?", id);
        return rs.isEmpty() ? null : rs.get(0);
    }

    public void deleteSeat(String id) {
        jdbc.update("delete from dc_order where person_id = ?", id);
        jdbc.update("delete from dc_person where id = ?", id);
    }

    public void saveOrder(String day, String personId, String content, boolean confirmed, double price) {
        String sql = "insert into dc_order (biz_day, person_id, content, confirmed, price, updated_at) "
                + "values (?, ?, ?, ?, ?, datetime('now','localtime')) "
                + "on conflict (biz_day, person_id) do update set "
                + "content = excluded.content, "
                + "confirmed = excluded.confirmed, "
                + "price = excluded.price, "
                + "updated_at = datetime('now','localtime')";

        // SQLite 同一时刻只允许一个写入，人多的时候会撞上 database is locked。
        // busy_timeout 已经会等一会，这里再兜三次，基本撞不上。
        for (int attempt = 1; ; attempt++) {
            try {
                jdbc.update(sql, day, personId, content, confirmed ? 1 : 0, price);
                return;
            } catch (DataAccessException e) {
                if (attempt >= 3 || !isLocked(e)) {
                    throw e;
                }
                try {
                    Thread.sleep(40L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    private static boolean isLocked(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String m = t.getMessage();
            if (m != null) {
                String low = m.toLowerCase();
                if (low.contains("sqlite_busy") || low.contains("database is locked")
                        || low.contains("sqlite_locked")) {
                    return true;
                }
            }
        }
        return false;
    }
}

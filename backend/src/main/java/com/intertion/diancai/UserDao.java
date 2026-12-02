package com.intertion.diancai;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 用户和登录凭证。密码用 salt + sha256 存，token 是随机串存表，7 天后过期。
 */
@Repository
public class UserDao {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final SecureRandom RND = new SecureRandom();

    private final JdbcTemplate jdbc;

    public UserDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /* ---------- 用户 ---------- */

    public Map<String, Object> findByUsername(String username) {
        List<Map<String, Object>> rs = jdbc.queryForList(
                "select id, username, password, role, sort_no from dc_user where username = ?", username);
        return rs.isEmpty() ? null : rs.get(0);
    }

    public Map<String, Object> findById(String id) {
        List<Map<String, Object>> rs = jdbc.queryForList(
                "select id, username, password, role, sort_no from dc_user where id = ?", id);
        return rs.isEmpty() ? null : rs.get(0);
    }

    public List<Map<String, Object>> list() {
        return jdbc.queryForList(
                "select id, username, role, sort_no, created_at from dc_user "
                        + "order by case when role = 'admin' then 0 else 1 end, sort_no, username");
    }

    public long count() {
        Integer n = jdbc.queryForObject("select count(*) from dc_user", Integer.class);
        return n == null ? 0 : n;
    }

    public String insert(String username, String rawPassword, String role) {
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Integer max = jdbc.queryForObject("select coalesce(max(sort_no), 0) from dc_user", Integer.class);
        jdbc.update("insert into dc_user (id, username, password, role, sort_no) values (?, ?, ?, ?, ?)",
                id, username, hash(rawPassword), role, (max == null ? 0 : max) + 1);
        return id;
    }

    public void delete(String id) {
        jdbc.update("delete from dc_token where user_id = ?", id);
        jdbc.update("delete from dc_user where id = ?", id);
    }

    public void updatePassword(String id, String rawPassword) {
        jdbc.update("update dc_user set password = ? where id = ?", hash(rawPassword), id);
        jdbc.update("delete from dc_token where user_id = ?", id);   // 改密码后旧登录作废
    }

    /* ---------- token ---------- */

    public String createToken(String userId, int days) {
        String token = UUID.randomUUID().toString().replace("-", "")
                + UUID.randomUUID().toString().replace("-", "");
        LocalDateTime expires = LocalDateTime.now().plusDays(days);
        jdbc.update("insert into dc_token (token, user_id, expires_at) values (?, ?, ?)",
                token, userId, expires.format(FMT));
        return token;
    }

    /** 有效就返回用户，过期或不存在返回 null */
    public Map<String, Object> userByToken(String token) {
        List<Map<String, Object>> rs = jdbc.queryForList(
                "select user_id, expires_at from dc_token where token = ?", token);
        if (rs.isEmpty()) {
            return null;
        }
        String expiresAt = String.valueOf(rs.get(0).get("expires_at"));
        if (LocalDateTime.parse(expiresAt, FMT).isBefore(LocalDateTime.now())) {
            deleteToken(token);
            return null;
        }
        return findById(String.valueOf(rs.get(0).get("user_id")));
    }

    public void deleteToken(String token) {
        jdbc.update("delete from dc_token where token = ?", token);
    }

    public void cleanExpiredTokens() {
        jdbc.update("delete from dc_token where expires_at < ?", LocalDateTime.now().format(FMT));
    }

    /* ---------- 密码 ---------- */

    private static String hash(String raw) {
        String salt = Long.toHexString(RND.nextLong());
        return salt + ":" + sha256(salt + raw);
    }

    public static boolean verify(String raw, String stored) {
        if (stored == null || stored.indexOf(':') < 0) {
            return false;
        }
        String salt = stored.substring(0, stored.indexOf(':'));
        return stored.equals(salt + ":" + sha256(salt + raw));
    }

    private static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("哈希失败", e);
        }
    }

    /** 对外输出时去掉密码字段 */
    public static Map<String, Object> safe(Map<String, Object> u) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", u.get("id"));
        m.put("username", u.get("username"));
        m.put("role", u.get("role"));
        return m;
    }
}

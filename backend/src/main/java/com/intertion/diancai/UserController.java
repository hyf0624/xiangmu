package com.intertion.diancai;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户管理。除了查看自己的信息，其余都要管理员。
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserDao users;

    public UserController(UserDao users) {
        this.users = users;
    }

    @GetMapping
    public List<Map<String, Object>> list(HttpServletRequest req) {
        requireAdmin(req);
        return users.list();
    }

    @PostMapping
    public Map<String, Object> add(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        requireAdmin(req);
        String username = str(body.get("username"));
        if (username.isEmpty()) {
            throw new IllegalArgumentException("用户名不能为空");
        }
        if (username.length() > 20) {
            throw new IllegalArgumentException("用户名最长 20 个字");
        }
        if (users.findByUsername(username) != null) {
            throw new IllegalArgumentException("「" + username + "」已经有了");
        }

        String pwd = str(body.get("password"));
        if (pwd.isEmpty()) {
            pwd = defaultPassword;
        }
        if (pwd.length() < 6) {
            throw new IllegalArgumentException("密码至少 6 位");
        }

        String id = users.insert(username, pwd, "user");
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("id", id);
        out.put("username", username);
        out.put("role", "user");
        out.put("password", pwd);       // 顺手回显，方便管理员告诉对方
        return out;
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> remove(HttpServletRequest req, @PathVariable("id") String id) {
        Map<String, Object> me = requireAdmin(req);
        if (id.equals(String.valueOf(me.get("id")))) {
            throw new IllegalArgumentException("不能删自己");
        }
        users.delete(id);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("ok", true);
        return out;
    }

    /** 管理员重置别人密码 */
    @PutMapping("/{id}/password")
    public Map<String, Object> resetPassword(HttpServletRequest req, @PathVariable("id") String id,
                                             @RequestBody Map<String, Object> body) {
        requireAdmin(req);
        if (users.findById(id) == null) {
            throw new IllegalArgumentException("没有这个用户");
        }
        String pwd = str(body.get("password"));
        if (pwd.isEmpty()) {
            pwd = defaultPassword;
        }
        if (pwd.length() < 6) {
            throw new IllegalArgumentException("密码至少 6 位");
        }
        users.updatePassword(id, pwd);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("ok", true);
        out.put("password", pwd);
        return out;
    }

    @org.springframework.beans.factory.annotation.Value("${app.default-password}")
    private String defaultPassword;

    @SuppressWarnings("unchecked")
    private static Map<String, Object> requireAdmin(HttpServletRequest req) {
        Map<String, Object> me = (Map<String, Object>) req.getAttribute("currentUser");
        if (me == null || !"admin".equals(String.valueOf(me.get("role")))) {
            throw new IllegalStateException("只有管理员能做这个");
        }
        return me;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}

package com.intertion.diancai;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** 登录凭证有效期 */

    @org.springframework.beans.factory.annotation.Value("${app.token-days}")
    private int tokenDays;

    private final UserDao users;

    public AuthController(UserDao users) {
        this.users = users;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        if (username.isEmpty() || password.isEmpty()) {
            throw new IllegalArgumentException("用户名和密码都要填");
        }

        Map<String, Object> u = users.findByUsername(username);
        if (u == null || !UserDao.verify(password, String.valueOf(u.get("password")))) {
            throw new IllegalArgumentException("用户名或密码不对");
        }

        users.cleanExpiredTokens();
        String token = users.createToken(String.valueOf(u.get("id")), tokenDays);

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("token", token);
        out.put("user", UserDao.safe(u));
        out.put("expiresInDays", tokenDays);
        return out;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest req) {
        return UserDao.safe(current(req));
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest req) {
        Object token = req.getAttribute("token");
        if (token != null) {
            users.deleteToken(String.valueOf(token));
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("ok", true);
        return out;
    }

    /** 自己改密码 */
    @PutMapping("/password")
    public Map<String, Object> changePassword(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        Map<String, Object> me = current(req);
        String oldPwd = str(body.get("oldPassword"));
        String newPwd = str(body.get("newPassword"));
        if (newPwd.length() < 6) {
            throw new IllegalArgumentException("新密码至少 6 位");
        }
        if (!UserDao.verify(oldPwd, String.valueOf(me.get("password")))) {
            throw new IllegalArgumentException("原密码不对");
        }
        users.updatePassword(String.valueOf(me.get("id")), newPwd);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("ok", true);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> current(HttpServletRequest req) {
        return (Map<String, Object>) req.getAttribute("currentUser");
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}

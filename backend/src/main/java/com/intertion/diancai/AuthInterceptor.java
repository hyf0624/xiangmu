package com.intertion.diancai;

import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Map;

/**
 * 除了登录接口，/api/** 全要带 token。
 * 验过了就把当前用户塞进 request，Controller 里直接取。
 */
public class AuthInterceptor implements HandlerInterceptor {

    private final UserDao users;

    public AuthInterceptor(UserDao users) {
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
            return true;
        }

        String auth = req.getHeader("Authorization");
        String token = null;
        if (auth != null && auth.startsWith("Bearer ")) {
            token = auth.substring(7).trim();
        }

        if (token == null || token.isEmpty()) {
            return reject(resp, "请先登录");
        }

        Map<String, Object> user = users.userByToken(token);
        if (user == null) {
            return reject(resp, "登录已过期，请重新登录");
        }

        req.setAttribute("currentUser", user);
        req.setAttribute("token", token);
        return true;
    }

    private boolean reject(HttpServletResponse resp, String msg) throws Exception {
        resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        resp.setCharacterEncoding("UTF-8");
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write("{\"error\":\"" + msg + "\"}");
        return false;
    }
}

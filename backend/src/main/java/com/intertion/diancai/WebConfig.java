package com.intertion.diancai;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final UserDao users;

    public WebConfig(UserDao users) {
        this.users = users;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuthInterceptor(users))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login");   // 登录接口本身不需要 token
    }
}

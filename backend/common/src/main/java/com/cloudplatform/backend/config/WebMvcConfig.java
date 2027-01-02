package com.cloudplatform.backend.config;

import com.cloudplatform.backend.interceptor.SaLoginInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置：注册 Sa-Token 鉴权拦截器并放行公开路径。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /** 公开访问路径（接口文档、监控与认证入口） */
    public static final String[] WHITE_LIST = {
            "/login",
            "/register",
            "/send/code",
            "/captcha",
            "/doc.html",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/webjars/**",
            "/favicon.ico",
            "/druid/**"
    };

    @Autowired
    private SaLoginInterceptor saLoginInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(saLoginInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(WHITE_LIST);
    }
}

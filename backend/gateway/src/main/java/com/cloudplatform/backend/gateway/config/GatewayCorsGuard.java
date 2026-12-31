package com.cloudplatform.backend.gateway.config;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CORS 配置安全守卫：生产环境禁止 allowedOriginPatterns 全放行（*）。
 *
 * <p>仅绑定网关 globalcors 配置用于启动校验，不影响 Spring Cloud Gateway 自身的 CORS 处理。
 */
@Data
@Component
@ConfigurationProperties(prefix = "spring.cloud.gateway.server.webflux.globalcors")
public class GatewayCorsGuard {

    private final Environment environment;
    private Map<String, CorsConfiguration> corsConfigurations = new HashMap<>();

    public GatewayCorsGuard(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    public void validate() {
        boolean prod = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "prod".equalsIgnoreCase(p) || "production".equalsIgnoreCase(p));
        if (!prod) {
            return;
        }
        for (Map.Entry<String, CorsConfiguration> entry : corsConfigurations.entrySet()) {
            CorsConfiguration config = entry.getValue();
            if (config == null) {
                continue;
            }
            List<String> origins = config.getAllowedOriginPatterns();
            if (origins.stream().anyMatch(origin ->
                    origin != null && origin.replace("*", "").isBlank())) {
                throw new IllegalStateException("生产环境禁止 CORS 全放行，请为 gateway.allowedOriginPatterns 配置具体域名白名单：路径 " + entry.getKey());
            }
        }
    }
}

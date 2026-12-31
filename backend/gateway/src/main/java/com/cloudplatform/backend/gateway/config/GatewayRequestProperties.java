package com.cloudplatform.backend.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关请求体限制与流式路径配置。
 */
@Data
@ConfigurationProperties(prefix = "gateway")
public class GatewayRequestProperties {

    private Body body = new Body();
    private Sse sse = new Sse();
    private AccessLog accessLog = new AccessLog();

    @Data
    public static class Body {
        /** 请求体大小上限，默认 10MB */
        private DataSize maxSize = DataSize.ofMegabytes(10);
    }

    @Data
    public static class Sse {
        /** 需要 SSE 流式保障的路径前缀，默认 /api/agent/chat */
        private List<String> paths = new ArrayList<>(List.of("/api/agent/chat"));
    }

    @Data
    public static class AccessLog {
        /** 是否开启访问日志，默认开启 */
        private boolean enabled = true;
        /** 需要排除的高频路径前缀（健康检查、图标等） */
        private List<String> excludePaths = new ArrayList<>(List.of("/actuator/health", "/favicon.ico"));
        /** 是否记录查询参数，默认关闭以避免 URL 中的敏感参数入日志 */
        private boolean logQuery = false;
    }
}

package com.cloudplatform.backend.gateway.filter;

import com.cloudplatform.backend.gateway.config.GatewayRequestProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 网关访问日志过滤器（D2）。
 *
 * <p>记录 method、path、status、耗时、客户端 IP、userId、traceId，输出到独立 logger {@code gateway.access}。
 * 全程非阻塞：只装饰响应捕获状态码，不缓存请求/响应体，SSE 长流在响应结束时才输出一条完整日志。
 * 默认不记录 query 参数，避免 token/密码等敏感信息落盘。
 */
@Component
public class AccessLogFilter implements WebFilter, Ordered {

    private static final Logger ACCESS_LOG = LoggerFactory.getLogger("gateway.access");

    /** 由后续身份透传过滤器（B3）写入，未实现前保持 "-"，不信任客户端伪造的 X-User-Id */
    public static final String USER_ID_ATTR = AccessLogFilter.class.getName() + ".USER_ID";

    private static final Set<String> SENSITIVE_QUERY_KEYS =
            Set.of("token", "password", "secret", "authorization", "code", "access_key", "accesskey");

    private final GatewayRequestProperties properties;

    public AccessLogFilter(GatewayRequestProperties properties) {
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!properties.getAccessLog().isEnabled()) {
            return chain.filter(exchange);
        }

        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        if (isExcluded(path)) {
            return chain.filter(exchange);
        }

        long start = System.nanoTime();
        AtomicInteger statusRef = new AtomicInteger();
        ServerHttpResponse response = exchange.getResponse();
        ServerHttpResponseDecorator decorator = new ServerHttpResponseDecorator(response) {
            @Override
            public boolean setStatusCode(HttpStatusCode status) {
                statusRef.set(status.value());
                return super.setStatusCode(status);
            }

            @Override
            public boolean setRawStatusCode(Integer status) {
                if (status != null) {
                    statusRef.set(status);
                }
                return super.setRawStatusCode(status);
            }
        };

        String method = request.getMethod().name();
        String clientIp = resolveClientIp(request);
        String traceId = sanitize(String.valueOf(exchange.getAttributes().getOrDefault(TraceIdFilter.TRACE_ID_ATTR, "-")));
        String query = properties.getAccessLog().isLogQuery()
                ? maskQuery(request.getURI().getRawQuery()) : "";

        return chain.filter(exchange.mutate().response(decorator).build())
                .doFinally(signal -> {
                    int status = statusRef.get();
                    if (status == 0) {
                        Integer raw = decorator.getRawStatusCode();
                        status = raw != null ? raw : 0;
                    }
                    long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                    Object userId = exchange.getAttributes().get(USER_ID_ATTR);
                    String user = userId == null ? "-" : sanitize(String.valueOf(userId));
                    if (ACCESS_LOG.isInfoEnabled()) {
                        ACCESS_LOG.info("access method={} path={}{} status={} durationMs={} ip={} userId={} traceId={}",
                                method, sanitize(path), query, status, durationMs, clientIp, user, traceId);
                    }
                });
    }

    private boolean isExcluded(String path) {
        return properties.getAccessLog().getExcludePaths().stream().anyMatch(path::startsWith);
    }

    private String resolveClientIp(ServerHttpRequest request) {
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return sanitize(forwarded.split(",", 2)[0].trim());
        }
        if (request.getRemoteAddress() != null && request.getRemoteAddress().getAddress() != null) {
            return sanitize(request.getRemoteAddress().getAddress().getHostAddress());
        }
        return "-";
    }

    private String maskQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return "";
        }
        StringBuilder masked = new StringBuilder("?");
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            String key = idx >= 0 ? pair.substring(0, idx) : pair;
            if (masked.length() > 1) {
                masked.append('&');
            }
            if (SENSITIVE_QUERY_KEYS.contains(key.toLowerCase())) {
                masked.append(sanitize(key)).append("=***");
            } else {
                masked.append(sanitize(pair));
            }
        }
        return masked.toString();
    }

    private String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        return value.replaceAll("[\\r\\n\\t]", " ");
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}

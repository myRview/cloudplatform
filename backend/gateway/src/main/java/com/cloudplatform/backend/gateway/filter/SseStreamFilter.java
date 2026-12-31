package com.cloudplatform.backend.gateway.filter;

import com.cloudplatform.backend.gateway.config.GatewayRequestProperties;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * SSE 流式专项保障过滤器（A5）。
 *
 * <p>针对流式问答路径：
 * <ul>
 *   <li>剥离 Accept-Encoding，避免下游 gzip 压缩攒块导致首字与 token_usage 事件延迟；</li>
 *   <li>设置 no-cache / no-transform / X-Accel-Buffering: no，禁止中间代理缓冲；</li>
 *   <li>网关本身不缓冲、不改写响应体、不做重试与重定向，流式数据由 NettyRoutingFilter 直接透传。</li>
 * </ul>
 */
@Component
public class SseStreamFilter implements WebFilter, Ordered {

    private final GatewayRequestProperties properties;

    public SseStreamFilter(GatewayRequestProperties properties) {
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        boolean ssePath = properties.getSse().getPaths().stream().anyMatch(path::startsWith);
        if (!ssePath) {
            return chain.filter(exchange);
        }

        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.remove(HttpHeaders.ACCEPT_ENCODING))
                .build();

        ServerHttpResponse response = exchange.getResponse();
        response.getHeaders().set(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        response.getHeaders().set("X-Accel-Buffering", "no");
        response.getHeaders().set("X-Content-Type-Options", "nosniff");

        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        return -80;
    }
}

package com.cloudplatform.backend.gateway.filter;

import com.cloudplatform.backend.gateway.config.GatewayRequestProperties;
import com.cloudplatform.backend.gateway.utils.GatewayResponseUtil;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 请求体大小限制过滤器（A4）。
 *
 * <p>先校验 Content-Length，对无 Content-Length 的分块传输（chunked）在读取请求体时累加字节数，
 * 超过阈值立即中止并返回 413 标准 JSON，避免大包打挂后端服务。
 */
@Component
public class RequestBodySizeFilter implements WebFilter, Ordered {

    private final GatewayRequestProperties properties;

    public RequestBodySizeFilter(GatewayRequestProperties properties) {
        this.properties = properties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        HttpMethod method = request.getMethod();
        if (method == HttpMethod.GET || method == HttpMethod.HEAD || method == HttpMethod.OPTIONS) {
            return chain.filter(exchange);
        }

        DataSize maxSize = properties.getBody().getMaxSize();
        long maxBytes = maxSize.toBytes();
        long contentLength = request.getHeaders().getContentLength();
        if (contentLength > maxBytes) {
            return tooLarge(exchange);
        }

        AtomicLong total = new AtomicLong();
        ServerHttpRequest decorated = new ServerHttpRequestDecorator(request) {
            @Override
            public Flux<DataBuffer> getBody() {
                return super.getBody().doOnNext(buffer -> {
                    long current = total.addAndGet(buffer.readableByteCount());
                    if (current > maxBytes) {
                        DataBufferUtils.release(buffer);
                        throw new PayloadTooLargeException();
                    }
                });
            }
        };

        return chain.filter(exchange.mutate().request(decorated).build())
                .onErrorResume(PayloadTooLargeException.class, e -> tooLarge(exchange));
    }

    private Mono<Void> tooLarge(ServerWebExchange exchange) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(new PayloadTooLargeException());
        }
        long bytes = properties.getBody().getMaxSize().toBytes();
        String readable = bytes >= 1024 * 1024 ? (bytes / (1024 * 1024)) + "MB" : (bytes / 1024) + "KB";
        return GatewayResponseUtil.json(exchange.getResponse(), HttpStatus.PAYLOAD_TOO_LARGE,
                413, "请求体过大，最大允许 " + readable);
    }

    @Override
    public int getOrder() {
        return -90;
    }

    private static class PayloadTooLargeException extends RuntimeException {
    }
}

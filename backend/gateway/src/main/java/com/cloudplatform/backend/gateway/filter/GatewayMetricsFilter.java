package com.cloudplatform.backend.gateway.filter;

import com.cloudplatform.backend.gateway.config.GatewayRequestProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 网关指标监控过滤器（D4）。
 *
 * <p>通过 Micrometer 暴露 Prometheus 指标：
 * <ul>
 *   <li>{@code gateway_requests_total}：按 route/method/status/outcome 统计请求量（QPS 可由此聚合）；</li>
 *   <li>{@code gateway_request_duration_seconds}：P50/P95/P99 分位数及直方图，按相同低基数标签统计；</li>
 *   <li>{@code gateway_active_requests}：当前在途请求数；</li>
 *   <li>{@code gateway_sse_active_streams}：当前活跃 SSE 长连接数。</li>
 * </ul>
 * 不读取或缓存响应体，SSE 连接的耗时在流结束后才记录，避免影响流式转发。
 */
@Component
public class GatewayMetricsFilter implements WebFilter, Ordered {

    private final MeterRegistry registry;
    private final GatewayRequestProperties properties;
    private final AtomicInteger activeRequests = new AtomicInteger();
    private final AtomicInteger activeSseStreams = new AtomicInteger();

    public GatewayMetricsFilter(MeterRegistry registry, GatewayRequestProperties properties) {
        this.registry = registry;
        this.properties = properties;
        Gauge.builder("gateway.active.requests", activeRequests, AtomicInteger::get)
                .description("当前网关在途请求数")
                .register(registry);
        Gauge.builder("gateway.sse.active.streams", activeSseStreams, AtomicInteger::get)
                .description("当前网关活跃 SSE 流式连接数")
                .register(registry);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        long start = System.nanoTime();
        boolean sse = isSse(exchange.getRequest().getURI().getPath());
        activeRequests.incrementAndGet();
        if (sse) {
            activeSseStreams.incrementAndGet();
        }

        AtomicInteger statusRef = new AtomicInteger();
        ServerHttpResponseDecorator decorator = new ServerHttpResponseDecorator(exchange.getResponse()) {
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

        return chain.filter(exchange.mutate().response(decorator).build())
                .doFinally(signal -> {
                    if (sse) {
                        activeSseStreams.decrementAndGet();
                    }
                    activeRequests.decrementAndGet();
                    record(exchange, statusRef.get(), decorator, System.nanoTime() - start);
                });
    }

    private void record(ServerWebExchange exchange, int capturedStatus,
                        ServerHttpResponseDecorator decorator, long elapsedNanos) {
        int status = capturedStatus;
        if (status == 0) {
            Integer raw = decorator.getRawStatusCode();
            status = raw != null ? raw : 0;
        }
        String statusTag = status > 0 ? String.valueOf(status) : "UNKNOWN";
        String outcome = status >= 500 ? "server_error" : status >= 400 ? "client_error" : "success";
        String[] tags = {
                "route", resolveRoute(exchange),
                "method", exchange.getRequest().getMethod().name(),
                "status", statusTag,
                "outcome", outcome
        };

        Counter.builder("gateway.requests.total")
                .description("网关请求总数")
                .tags(tags)
                .register(registry)
                .increment();

        Timer.builder("gateway.request.duration")
                .description("网关请求处理耗时")
                .tags(tags)
                .publishPercentiles(0.5, 0.95, 0.99)
                .publishPercentileHistogram()
                .register(registry)
                .record(elapsedNanos, TimeUnit.NANOSECONDS);
    }

    private String resolveRoute(ServerWebExchange exchange) {
        Object attr = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        if (attr instanceof Route route) {
            return route.getId();
        }
        String path = exchange.getRequest().getURI().getPath();
        if (path.startsWith("/api/agent/")) {
            return "agent-service-unmatched";
        }
        if (path.startsWith("/api/user/")) {
            return "user-service-unmatched";
        }
        return "unmatched";
    }

    private boolean isSse(String path) {
        return properties.getSse().getPaths().stream().anyMatch(path::startsWith);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}

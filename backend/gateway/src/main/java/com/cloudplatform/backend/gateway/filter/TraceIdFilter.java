package com.cloudplatform.backend.gateway.filter;

import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 全链路 TraceId 注入过滤器（D1）。
 *
 * <p>优先级最高：在白名单、请求体限制、SSE 保障等过滤器之前执行，保证包括 401/413 在内的所有响应
 * 都携带 X-Trace-Id。上游传入的合法 traceId 直接透传，非法或缺失时重新生成 32 位十六进制 ID，
 * 并剥离原始请求头中的异常值，防止日志注入。
 *
 * <p>下游 user / agent 由 common 的 TraceIdMdcFilter 读取该请求头写入 MDC，实现全链路日志串联。
 */
@Component
public class TraceIdFilter implements WebFilter, Ordered {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String TRACE_ID_ATTR = TraceIdFilter.class.getName() + ".TRACE_ID";

    /** 仅允许字母、数字、下划线、中划线，长度 8~64，防止换行等日志注入字符 */
    private static final Pattern VALID_TRACE_ID = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String traceId = resolveTraceId(exchange.getRequest());
        exchange.getAttributes().put(TRACE_ID_ATTR, traceId);
        exchange.getResponse().getHeaders().set(TRACE_ID_HEADER, traceId);

        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(TRACE_ID_HEADER);
                    headers.set(TRACE_ID_HEADER, traceId);
                })
                .build();

        ServerWebExchange mutated = exchange.mutate().request(request).build();
        mutated.getAttributes().put(TRACE_ID_ATTR, traceId);
        return chain.filter(mutated)
                .contextWrite(Context.of(TRACE_ID_ATTR, traceId));
    }

    private String resolveTraceId(ServerHttpRequest request) {
        String incoming = request.getHeaders().getFirst(TRACE_ID_HEADER);
        if (incoming != null) {
            String trimmed = incoming.trim();
            if (VALID_TRACE_ID.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}

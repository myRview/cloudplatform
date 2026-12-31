package com.cloudplatform.backend.logback;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 下游服务 TraceId MDC 过滤器（D1）。
 *
 * <p>由 common 模块提供，user / agent 服务自动加载：优先透传网关注入的 X-Trace-Id，
 * 无网关直连调用时自行生成，写入 MDC 供 logback 打印，并在请求结束时清理防止线程复用污染。
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class TraceIdMdcFilter extends OncePerRequestFilter {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";

    private static final Pattern VALID_TRACE_ID = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader(TRACE_ID_HEADER);
        if (traceId == null) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        } else {
            String trimmed = traceId.trim();
            traceId = VALID_TRACE_ID.matcher(trimmed).matches()
                    ? trimmed : UUID.randomUUID().toString().replace("-", "");
        }

        org.slf4j.MDC.put(MDC_KEY, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            org.slf4j.MDC.remove(MDC_KEY);
        }
    }
}

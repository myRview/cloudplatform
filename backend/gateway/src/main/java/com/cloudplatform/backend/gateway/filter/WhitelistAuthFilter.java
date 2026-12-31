package com.cloudplatform.backend.gateway.filter;

import com.cloudplatform.backend.gateway.utils.GatewayResponseUtil;
import com.cloudplatform.backend.gateway.config.GatewayWhitelistProperties;
import com.cloudplatform.backend.gateway.config.WhitelistPathMatcher;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * 网关放行白名单过滤器。
 *
 * <p>放行顺序：OPTIONS 预检 → 白名单路径 → 携带 Token 的请求。
 * 非白名单且未携带 Token 时直接返回 401，避免无效请求转发到下游服务。
 *
 * <p>本过滤器只做「是否存在 Token」的前置拦截，JWT 验签与角色/权限鉴权
 * 仍由下游服务内统一的 Sa-Token + Redis 缓存完成，保证全站鉴权标准一致。
 */
@Component
public class WhitelistAuthFilter implements WebFilter, Ordered {

    private final GatewayWhitelistProperties properties;
    private final WhitelistPathMatcher pathMatcher;

    public WhitelistAuthFilter(GatewayWhitelistProperties properties, WhitelistPathMatcher pathMatcher) {
        this.properties = properties;
        this.pathMatcher = pathMatcher;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!properties.isEnabled()) {
            return chain.filter(exchange);
        }

        ServerHttpRequest request = exchange.getRequest();
        if (properties.isAllowOptions() && HttpMethod.OPTIONS.matches(request.getMethod().name())) {
            return chain.filter(exchange);
        }

        if (pathMatcher.matches(request.getURI().getPath())) {
            return chain.filter(exchange);
        }

        String tokenName = StringUtils.hasText(properties.getTokenName())
                ? properties.getTokenName() : HttpHeaders.AUTHORIZATION;
        String token = request.getHeaders().getFirst(tokenName);
        if (StringUtils.hasText(token)) {
            return chain.filter(exchange);
        }

        return GatewayResponseUtil.json(exchange.getResponse(), HttpStatus.UNAUTHORIZED,
                401, "未登录或登录已过期");
    }

    @Override
    public int getOrder() {
        return -100;
    }
}

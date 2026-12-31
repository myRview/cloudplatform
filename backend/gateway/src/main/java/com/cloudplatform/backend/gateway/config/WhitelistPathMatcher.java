package com.cloudplatform.backend.gateway.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 白名单路径匹配器。
 *
 * <p>基于 WebFlux 原生的 {@link PathPatternParser}，支持 {@code **}、{@code *}、{@code ?} 与路径变量，
 * 匹配时只使用 URI 的 path 部分，自动忽略查询参数。
 */
@Component
public class WhitelistPathMatcher {

    private static final Logger log = LoggerFactory.getLogger(WhitelistPathMatcher.class);

    private final GatewayWhitelistProperties properties;
    private final PathPatternParser parser = new PathPatternParser();
    private final List<PathPattern> patterns = new CopyOnWriteArrayList<>();

    public WhitelistPathMatcher(GatewayWhitelistProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void refresh() {
        patterns.clear();
        List<String> paths = properties.getPaths();
        if (paths == null) {
            return;
        }
        for (String path : paths) {
            if (path == null || path.isBlank()) {
                continue;
            }
            String normalized = path.trim();
            if (!normalized.startsWith("/")) {
                normalized = "/" + normalized;
            }
            try {
                patterns.add(parser.parse(normalized));
            } catch (Exception e) {
                log.warn("网关白名单路径格式非法，已忽略: {}", normalized, e);
            }
        }
        log.info("网关放行白名单已加载，共 {} 条规则", patterns.size());
    }

    /**
     * 判断请求路径是否命中白名单。
     */
    public boolean matches(String path) {
        if (path == null || patterns.isEmpty()) {
            return false;
        }
        String normalized = path.startsWith("/") ? path : "/" + path;
        PathContainer container = PathContainer.parsePath(normalized);
        for (PathPattern pattern : patterns) {
            if (pattern.matches(container)) {
                return true;
            }
        }
        return false;
    }
}

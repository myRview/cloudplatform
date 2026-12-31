package com.cloudplatform.backend.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关放行白名单配置。
 *
 * <p>配置项前缀为 {@code gateway.whitelist}，支持在 Nacos Config 中动态调整。
 */
@Data
@ConfigurationProperties(prefix = "gateway.whitelist")
public class GatewayWhitelistProperties {

    /** 是否启用白名单前置拦截，false 时网关不做登录态拦截 */
    private boolean enabled = true;

    /** 放行路径列表，支持 Ant 风格通配符（如 /api/user/v3/api-docs/**） */
    private List<String> paths = new ArrayList<>();

    /** Token 请求头名称，与下游 Sa-Token 的 token-name 保持一致 */
    private String tokenName = "Authorization";

    /** 是否放行浏览器跨域预检 OPTIONS 请求 */
    private boolean allowOptions = true;
}

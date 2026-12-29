package com.cloudplatform.backend.config;

import cn.dev33.satoken.jwt.SaJwtUtil;
import cn.dev33.satoken.jwt.StpLogicJwtForSimple;
import cn.dev33.satoken.stp.StpLogic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * Sa-Token JWT 模式配置。
 *
 * <p>基于 Simple 模式：签发标准三段式 JWT（HS256 签名，含 loginId、loginType、exp/rnStr），
 * 同时保留 Redis 会话管理，支持 logoutByTokenValue、踢人下线与 SaSession 读写；
 * 相比纯无状态 JWT，可做到登出后 Token 立即失效。
 *
 * <p>user / agent 共用 common 中的该配置，保证跨服务 Token 签发与解析一致。
 */
@Configuration
public class SaTokenJwtConfig {

    @Bean
    public StpLogic stpLogic() {
        return new StpLogicJwtForSimple() {
            @Override
            public String createTokenValue(Object loginId, String loginType, long timeout,
                                           Map<String, Object> extraData) {
                // 附加 exp（timeout 秒），过期时间同时由 Redis 会话兜底
                return SaJwtUtil.createToken(loginType, loginId, loginType, timeout, extraData, jwtSecretKey());
            }
        };
    }
}

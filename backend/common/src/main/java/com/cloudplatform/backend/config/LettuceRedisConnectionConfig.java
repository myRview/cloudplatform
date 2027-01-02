package com.cloudplatform.backend.config;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulConnection;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettucePoolingClientConfiguration;
import org.springframework.util.StringUtils;

/**
 * Redis 连接工厂配置：显式使用 Lettuce 作为 spring-data-redis 的底层实现。
 *
 * <p>背景：common 引入了 redisson-spring-boot-starter（agent 的分布式锁需要 RedissonClient），
 * 其 RedissonAutoConfiguration 默认会用 RedissonConnectionFactory 顶替 Lettuce。
 * 但 redisson-spring-data-35 的 {@code set()} 不支持 Redis 6 的 KEEPTTL，
 * 会把 Sa-Token 1.46 更新会话时传入的 {@code Expiration.keepTtl()} 哨兵值（-2 秒）
 * 翻译成非法的 {@code SET ... PX -2000 XX}，导致登录接口报
 * {@code ERR invalid expire time in 'set' command}。
 *
 * <p>RedissonConnectionFactory 带有 {@code @ConditionalOnMissingBean(RedisConnectionFactory.class)}，
 * 此处显式声明 Lettuce 实现后它会自动让位，而 RedissonClient 仍由 RedissonAutoConfiguration 创建，
 * 不影响 agent 的 {@code RLock} 分布式锁。
 *
 * <p>连接参数统一从 {@code spring.data.redis.*} 读取，与 Spring Boot 原生自动配置保持一致。
 */
@Configuration
@EnableConfigurationProperties(RedisProperties.class)
public class LettuceRedisConnectionConfig {

    @Bean
    public RedisConnectionFactory redisConnectionFactory(RedisProperties properties) {
        LettuceClientConfiguration clientConfig = buildClientConfig(properties);
        RedisStandaloneConfiguration standalone = new RedisStandaloneConfiguration();

        if (StringUtils.hasText(properties.getUrl())) {
            RedisURI uri = RedisURI.create(properties.getUrl());
            standalone.setHostName(uri.getHost());
            standalone.setPort(uri.getPort());
            standalone.setDatabase(uri.getDatabase());
            if (StringUtils.hasText(uri.getUsername())) {
                standalone.setUsername(uri.getUsername());
            }
            if (uri.getPassword() != null && uri.getPassword().length > 0) {
                standalone.setPassword(new String(uri.getPassword()));
            }
        } else {
            standalone.setHostName(properties.getHost());
            standalone.setPort(properties.getPort());
            standalone.setDatabase(properties.getDatabase());
            if (StringUtils.hasText(properties.getUsername())) {
                standalone.setUsername(properties.getUsername());
            }
            if (StringUtils.hasText(properties.getPassword())) {
                standalone.setPassword(properties.getPassword());
            }
        }
        return new LettuceConnectionFactory(standalone, clientConfig);
    }

    private LettuceClientConfiguration buildClientConfig(RedisProperties properties) {
        RedisProperties.Pool pool = properties.getLettuce().getPool();
        LettuceClientConfiguration.LettuceClientConfigurationBuilder builder =
                pool != null && Boolean.TRUE.equals(pool.getEnabled())
                        ? LettucePoolingClientConfiguration.builder().poolConfig(buildPoolConfig(pool))
                        : LettuceClientConfiguration.builder();

        if (properties.getTimeout() != null) {
            builder.commandTimeout(properties.getTimeout());
        }
        if (StringUtils.hasText(properties.getClientName())) {
            builder.clientName(properties.getClientName());
        }
        if (properties.getSsl() != null && properties.getSsl().isEnabled()) {
            builder.useSsl();
        }
        if (properties.getLettuce().getShutdownTimeout() != null) {
            builder.shutdownTimeout(properties.getLettuce().getShutdownTimeout());
        }

        ClientOptions.Builder clientOptions = ClientOptions.builder();
        if (properties.getConnectTimeout() != null) {
            clientOptions.socketOptions(SocketOptions.builder()
                    .connectTimeout(properties.getConnectTimeout())
                    .build());
        }
        builder.clientOptions(clientOptions.build());
        return builder.build();
    }

    private GenericObjectPoolConfig<StatefulConnection<?, ?>> buildPoolConfig(RedisProperties.Pool pool) {
        GenericObjectPoolConfig<StatefulConnection<?, ?>> config = new GenericObjectPoolConfig<>();
        config.setMaxIdle(pool.getMaxIdle());
        config.setMinIdle(pool.getMinIdle());
        config.setMaxTotal(pool.getMaxActive());
        if (pool.getMaxWait() != null) {
            config.setMaxWait(pool.getMaxWait());
        }
        if (pool.getTimeBetweenEvictionRuns() != null) {
            config.setTimeBetweenEvictionRuns(pool.getTimeBetweenEvictionRuns());
        }
        return config;
    }
}

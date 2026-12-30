package com.cloudplatform.backend.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 用户鉴权信息 Redis 缓存（供 user / agent 等所有服务共享）。
 *
 * <p>缓存键：{@code rbac:user:auth:{userId}} -> {@link UserAuthInfo} JSON。
 * 登录、角色/权限变更时由 user 服务主动刷新；其余服务只读 Redis，无需访问业务库。
 *
 * <p>过期时间默认 2 小时，并附加不超过 TTL 10%（上限 5 分钟）的随机抖动，防止缓存雪崩。
 */
@Component
public class UserAuthCache {

    private static final Logger log = LoggerFactory.getLogger(UserAuthCache.class);

    public static final String KEY_PREFIX = "rbac:user:auth:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${rbac.cache.user-auth-ttl-seconds:7200}")
    private long ttlSeconds = 7200;

    public UserAuthCache(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /** 读取用户鉴权缓存；未命中或内容不可用时返回 Optional.empty() */
    public Optional<UserAuthInfo> get(Integer userId) {
        if (userId == null) {
            return Optional.empty();
        }
        try {
            String json = redisTemplate.opsForValue().get(key(userId));
            if (json == null) {
                return Optional.empty();
            }
            return Optional.ofNullable(objectMapper.readValue(json, UserAuthInfo.class));
        } catch (Exception e) {
            log.warn("读取用户鉴权缓存失败, userId={}", userId, e);
            return Optional.empty();
        }
    }

    /** 写入用户鉴权缓存，自动补充更新时间并设置带抖动的过期时间 */
    public void put(UserAuthInfo info) {
        if (info == null || info.getUserId() == null) {
            return;
        }
        try {
            info.setUpdateTime(System.currentTimeMillis());
            redisTemplate.opsForValue().set(key(info.getUserId()), objectMapper.writeValueAsString(info), ttl());
        } catch (Exception e) {
            log.warn("写入用户鉴权缓存失败, userId={}", info.getUserId(), e);
        }
    }

    /** 删除单个用户的鉴权缓存（下次鉴权按需回源重建） */
    public void evict(Integer userId) {
        if (userId == null) {
            return;
        }
        try {
            redisTemplate.delete(key(userId));
        } catch (Exception e) {
            log.warn("删除用户鉴权缓存失败, userId={}", userId, e);
        }
    }

    /** 清理全部用户鉴权缓存（权限定义变更等影响全量用户的场景） */
    public void evictAll() {
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions()
                .match(KEY_PREFIX + "*")
                .count(100)
                .build())) {
            List<String> keys = new ArrayList<>();
            while (cursor.hasNext()) {
                keys.add(cursor.next());
            }
            if (!keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (Exception e) {
            log.warn("清理全部用户鉴权缓存失败", e);
        }
    }

    /** 在事务提交后执行缓存同步；无事务时立即执行 */
    public static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private String key(Integer userId) {
        return KEY_PREFIX + userId;
    }

    private Duration ttl() {
        long jitter = Math.min(300, ttlSeconds / 10);
        long seconds = ttlSeconds + (jitter > 0 ? ThreadLocalRandom.current().nextLong(jitter + 1) : 0);
        return Duration.ofSeconds(seconds);
    }
}

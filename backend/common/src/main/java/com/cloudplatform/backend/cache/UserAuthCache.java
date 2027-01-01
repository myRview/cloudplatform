package com.cloudplatform.backend.cache;

import com.cloudplatform.backend.vo.UserAuthInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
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

    public static final String KEY_PREFIX = "rbac:user:auth:";

    private final RedisCache redisCache;

    @Value("${rbac.cache.user-auth-ttl-seconds:7200}")
    private long ttlSeconds = 7200;

    public UserAuthCache(RedisCache redisCache) {
        this.redisCache = redisCache;
    }

    /** 读取用户鉴权缓存；未命中或内容不可用时返回 Optional.empty() */
    public Optional<UserAuthInfo> get(Integer userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(redisCache.getObject(key(userId), UserAuthInfo.class));
    }

    /** 写入用户鉴权缓存，自动补充更新时间并设置带抖动的过期时间 */
    public void put(UserAuthInfo info) {
        if (info == null || info.getUserId() == null) {
            return;
        }
        info.setUpdateTime(System.currentTimeMillis());
        redisCache.setObject(key(info.getUserId()), info, ttl());
    }

    /** 删除单个用户的鉴权缓存（下次鉴权按需回源重建） */
    public void evict(Integer userId) {
        if (userId == null) {
            return;
        }
        redisCache.delete(key(userId));
    }

    /** 清理全部用户鉴权缓存（权限定义变更等影响全量用户的场景） */
    public void evictAll() {
        redisCache.delete(redisCache.keys(KEY_PREFIX + "*"));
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

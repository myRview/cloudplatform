package com.cloudplatform.backend.cache;

import com.cloudplatform.backend.vo.PermissionVO;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 角色权限 Redis 缓存。
 *
 * <p>缓存键：
 * <ul>
 *   <li>{@code rbac:role:permission:{roleId}} -> 该角色的权限列表 JSON（含空列表，避免缓存穿透）</li>
 *   <li>{@code rbac:permission:enabled-codes} -> 全部启用权限码 JSON（供管理员权限回显）</li>
 * </ul>
 *
 * <p>过期时间默认 30 分钟，并附加不超过 TTL 10%（上限 5 分钟）的随机抖动，避免批量失效引起缓存雪崩。
 * 所有写操作支持在事务提交后执行，防止事务回滚后出现脏缓存。
 */
@Component
public class RolePermissionCache {

    private static final String ROLE_KEY_PREFIX = "rbac:role:permission:";
    private static final String ENABLED_CODES_KEY = "rbac:permission:enabled-codes";
    private static final TypeReference<List<PermissionVO>> PERMISSION_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {};

    private final RedisCache redisCache;

    @Value("${rbac.cache.role-permission-ttl-seconds:1800}")
    private long ttlSeconds = 1800;

    public RolePermissionCache(RedisCache redisCache) {
        this.redisCache = redisCache;
    }

    /** 读取角色权限缓存；Optional.empty() 表示未命中或缓存内容不可用 */
    public Optional<List<PermissionVO>> getRolePermissions(Integer roleId) {
        if (roleId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(redisCache.getObject(roleKey(roleId), PERMISSION_LIST_TYPE));
    }

    /** 写入角色权限缓存（含空列表），带过期时间与随机抖动 */
    public void putRolePermissions(Integer roleId, List<PermissionVO> permissions) {
        if (roleId == null) {
            return;
        }
        redisCache.setObject(roleKey(roleId), permissions, ttl());
    }

    /** 删除单个角色的权限缓存 */
    public void evictRolePermissions(Integer roleId) {
        if (roleId == null) {
            return;
        }
        redisCache.delete(roleKey(roleId));
    }

    /** 清理全部角色权限缓存（权限本身被修改/删除时，所有角色快照均可能失效） */
    public void evictAllRolePermissions() {
        redisCache.delete(redisCache.keys(ROLE_KEY_PREFIX + "*"));
    }

    /** 读取全部启用权限码缓存 */
    public Optional<List<String>> getEnabledCodes() {
        return Optional.ofNullable(redisCache.getObject(ENABLED_CODES_KEY, STRING_LIST_TYPE));
    }

    /** 写入全部启用权限码缓存 */
    public void putEnabledCodes(List<String> codes) {
        redisCache.setObject(ENABLED_CODES_KEY, codes, ttl());
    }

    /** 删除全部启用权限码缓存 */
    public void evictEnabledCodes() {
        redisCache.delete(ENABLED_CODES_KEY);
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

    private String roleKey(Integer roleId) {
        return ROLE_KEY_PREFIX + roleId;
    }

    private Duration ttl() {
        long jitter = Math.min(300, ttlSeconds / 10);
        long seconds = ttlSeconds + (jitter > 0 ? ThreadLocalRandom.current().nextLong(jitter + 1) : 0);
        return Duration.ofSeconds(seconds);
    }
}

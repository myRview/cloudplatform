package com.cloudplatform.backend.cache;

import com.cloudplatform.backend.vo.PermissionVO;
import com.fasterxml.jackson.core.type.TypeReference;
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

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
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

    private static final Logger log = LoggerFactory.getLogger(RolePermissionCache.class);

    private static final String ROLE_KEY_PREFIX = "rbac:role:permission:";
    private static final String ENABLED_CODES_KEY = "rbac:permission:enabled-codes";
    private static final TypeReference<List<PermissionVO>> PERMISSION_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {};

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${rbac.cache.role-permission-ttl-seconds:1800}")
    private long ttlSeconds = 1800;

    public RolePermissionCache(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /** 读取角色权限缓存；Optional.empty() 表示未命中或缓存内容不可用 */
    public Optional<List<PermissionVO>> getRolePermissions(Integer roleId) {
        if (roleId == null) {
            return Optional.empty();
        }
        try {
            String json = redisTemplate.opsForValue().get(roleKey(roleId));
            if (json == null) {
                return Optional.empty();
            }
            return Optional.ofNullable(objectMapper.readValue(json, PERMISSION_LIST_TYPE));
        } catch (Exception e) {
            log.warn("读取角色权限缓存失败, roleId={}", roleId, e);
            return Optional.empty();
        }
    }

    /** 写入角色权限缓存（含空列表），带过期时间与随机抖动 */
    public void putRolePermissions(Integer roleId, List<PermissionVO> permissions) {
        if (roleId == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(roleKey(roleId), toJson(permissions), ttl());
        } catch (Exception e) {
            log.warn("写入角色权限缓存失败, roleId={}", roleId, e);
        }
    }

    /** 删除单个角色的权限缓存 */
    public void evictRolePermissions(Integer roleId) {
        if (roleId == null) {
            return;
        }
        try {
            redisTemplate.delete(roleKey(roleId));
        } catch (Exception e) {
            log.warn("删除角色权限缓存失败, roleId={}", roleId, e);
        }
    }

    /** 清理全部角色权限缓存（权限本身被修改/删除时，所有角色快照均可能失效） */
    public void evictAllRolePermissions() {
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions()
                .match(ROLE_KEY_PREFIX + "*")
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
            log.warn("清理全部角色权限缓存失败", e);
        }
    }

    /** 读取全部启用权限码缓存 */
    public Optional<List<String>> getEnabledCodes() {
        try {
            String json = redisTemplate.opsForValue().get(ENABLED_CODES_KEY);
            if (json == null) {
                return Optional.empty();
            }
            return Optional.ofNullable(objectMapper.readValue(json, STRING_LIST_TYPE));
        } catch (Exception e) {
            log.warn("读取启用权限码缓存失败", e);
            return Optional.empty();
        }
    }

    /** 写入全部启用权限码缓存 */
    public void putEnabledCodes(List<String> codes) {
        try {
            redisTemplate.opsForValue().set(ENABLED_CODES_KEY, toJson(codes), ttl());
        } catch (Exception e) {
            log.warn("写入启用权限码缓存失败", e);
        }
    }

    /** 删除全部启用权限码缓存 */
    public void evictEnabledCodes() {
        try {
            redisTemplate.delete(ENABLED_CODES_KEY);
        } catch (Exception e) {
            log.warn("删除启用权限码缓存失败", e);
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

    private String roleKey(Integer roleId) {
        return ROLE_KEY_PREFIX + roleId;
    }

    private Duration ttl() {
        long jitter = Math.min(300, ttlSeconds / 10);
        long seconds = ttlSeconds + (jitter > 0 ? ThreadLocalRandom.current().nextLong(jitter + 1) : 0);
        return Duration.ofSeconds(seconds);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (IOException e) {
            throw new IllegalStateException("权限缓存序列化失败", e);
        }
    }
}

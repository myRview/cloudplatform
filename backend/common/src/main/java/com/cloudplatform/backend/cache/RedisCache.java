package com.cloudplatform.backend.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 缓存统一封装，供所有模块共享。
 *
 * <p>内部注入 {@link StringRedisTemplate} 与各数据类型操作入口，统一以字符串为值，
 * 并提供 JSON 对象存取便捷方法；所有操作异常均降级为安全默认值并记录告警，
 * 避免 Redis 抖动导致业务或鉴权链路中断。
 */
@Component
public class RedisCache {

    private static final Logger log = LoggerFactory.getLogger(RedisCache.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisCache(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    // ==================== Key 通用操作 ====================

    public Boolean hasKey(String key) {
        try {
            return redisTemplate.hasKey(key);
        } catch (Exception e) {
            log.warn("Redis hasKey 失败, key={}", key, e);
            return false;
        }
    }

    public Boolean delete(String key) {
        try {
            return redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("Redis delete 失败, key={}", key, e);
            return false;
        }
    }

    public Long delete(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return 0L;
        }
        try {
            return redisTemplate.delete(keys);
        } catch (Exception e) {
            log.warn("Redis 批量 delete 失败, count={}", keys.size(), e);
            return 0L;
        }
    }

    public void expire(String key, Duration timeout) {
        try {
            redisTemplate.expire(key, timeout);
        } catch (Exception e) {
            log.warn("Redis expire 失败, key={}", key, e);
        }
    }

    public Long getExpire(String key) {
        try {
            return redisTemplate.getExpire(key);
        } catch (Exception e) {
            log.warn("Redis getExpire 失败, key={}", key, e);
            return null;
        }
    }

    public void rename(String oldKey, String newKey) {
        try {
            redisTemplate.rename(oldKey, newKey);
        } catch (Exception e) {
            log.warn("Redis rename 失败, oldKey={}, newKey={}", oldKey, newKey, e);
        }
    }

    /** 使用 SCAN 按模式匹配键，避免 KEYS 阻塞 */
    public Set<String> keys(String pattern) {
        Set<String> result = new LinkedHashSet<>();
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions()
                .match(pattern)
                .count(100)
                .build())) {
            while (cursor.hasNext()) {
                result.add(cursor.next());
            }
        } catch (Exception e) {
            log.warn("Redis SCAN 失败, pattern={}", pattern, e);
        }
        return result;
    }

    // ==================== String（Value） ====================

    public String get(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("Redis get 失败, key={}", key, e);
            return null;
        }
    }

    public void set(String key, String value) {
        try {
            redisTemplate.opsForValue().set(key, value);
        } catch (Exception e) {
            log.warn("Redis set 失败, key={}", key, e);
        }
    }

    public void set(String key, String value, Duration timeout) {
        try {
            redisTemplate.opsForValue().set(key, value, timeout);
        } catch (Exception e) {
            log.warn("Redis set 失败, key={}", key, e);
        }
    }

    public void set(String key, String value, long timeout, TimeUnit unit) {
        try {
            redisTemplate.opsForValue().set(key, value, timeout, unit);
        } catch (Exception e) {
            log.warn("Redis set 失败, key={}", key, e);
        }
    }

    public Boolean setIfAbsent(String key, String value, Duration timeout) {
        try {
            return redisTemplate.opsForValue().setIfAbsent(key, value, timeout);
        } catch (Exception e) {
            log.warn("Redis setIfAbsent 失败, key={}", key, e);
            return false;
        }
    }

    public Long increment(String key, long delta) {
        try {
            return redisTemplate.opsForValue().increment(key, delta);
        } catch (Exception e) {
            log.warn("Redis increment 失败, key={}", key, e);
            return null;
        }
    }

    public Long decrement(String key, long delta) {
        try {
            return redisTemplate.opsForValue().decrement(key, delta);
        } catch (Exception e) {
            log.warn("Redis decrement 失败, key={}", key, e);
            return null;
        }
    }

    /** 读取 JSON 对象；缓存未命中、内容不可用或 Redis 异常时返回 null */
    public <T> T getObject(String key, Class<T> type) {
        String json = get(key);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            log.warn("Redis JSON 反序列化失败, key={}", key, e);
            return null;
        }
    }

    public <T> T getObject(String key, TypeReference<T> type) {
        String json = get(key);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            log.warn("Redis JSON 反序列化失败, key={}", key, e);
            return null;
        }
    }

    /** 写入 JSON 对象，可传 null 表示不设置过期时间 */
    public void setObject(String key, Object value, Duration timeout) {
        try {
            String json = objectMapper.writeValueAsString(value);
            if (timeout == null) {
                redisTemplate.opsForValue().set(key, json);
            } else {
                redisTemplate.opsForValue().set(key, json, timeout);
            }
        } catch (Exception e) {
            log.warn("Redis JSON 写入失败, key={}", key, e);
        }
    }

    // ==================== Hash ====================

    public void hSet(String key, String hashKey, String value) {
        try {
            redisTemplate.opsForHash().put(key, hashKey, value);
        } catch (Exception e) {
            log.warn("Redis hSet 失败, key={}, hashKey={}", key, hashKey, e);
        }
    }

    public void hSetAll(String key, Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        try {
            redisTemplate.opsForHash().putAll(key, values);
        } catch (Exception e) {
            log.warn("Redis hSetAll 失败, key={}", key, e);
        }
    }

    public String hGet(String key, String hashKey) {
        try {
            Object value = redisTemplate.opsForHash().get(key, hashKey);
            return value == null ? null : value.toString();
        } catch (Exception e) {
            log.warn("Redis hGet 失败, key={}, hashKey={}", key, hashKey, e);
            return null;
        }
    }

    public Map<String, String> hGetAll(String key) {
        try {
            Map<Object, Object> raw = redisTemplate.opsForHash().entries(key);
            Map<String, String> result = new LinkedHashMap<>(raw.size());
            raw.forEach((k, v) -> result.put(String.valueOf(k), v == null ? null : v.toString()));
            return result;
        } catch (Exception e) {
            log.warn("Redis hGetAll 失败, key={}", key, e);
            return Collections.emptyMap();
        }
    }

    public Long hDelete(String key, Object... hashKeys) {
        try {
            return redisTemplate.opsForHash().delete(key, hashKeys);
        } catch (Exception e) {
            log.warn("Redis hDelete 失败, key={}", key, e);
            return 0L;
        }
    }

    public Boolean hExists(String key, String hashKey) {
        try {
            return redisTemplate.opsForHash().hasKey(key, hashKey);
        } catch (Exception e) {
            log.warn("Redis hExists 失败, key={}, hashKey={}", key, hashKey, e);
            return false;
        }
    }

    public Long hSize(String key) {
        try {
            return redisTemplate.opsForHash().size(key);
        } catch (Exception e) {
            log.warn("Redis hSize 失败, key={}", key, e);
            return 0L;
        }
    }

    public Long hIncrement(String key, String hashKey, long delta) {
        try {
            return redisTemplate.opsForHash().increment(key, hashKey, delta);
        } catch (Exception e) {
            log.warn("Redis hIncrement 失败, key={}, hashKey={}", key, hashKey, e);
            return null;
        }
    }

    // ==================== List ====================

    public Long lPush(String key, String... values) {
        if (values == null || values.length == 0) {
            return 0L;
        }
        try {
            return redisTemplate.opsForList().leftPushAll(key, values);
        } catch (Exception e) {
            log.warn("Redis lPush 失败, key={}", key, e);
            return 0L;
        }
    }

    public Long rPush(String key, String... values) {
        if (values == null || values.length == 0) {
            return 0L;
        }
        try {
            return redisTemplate.opsForList().rightPushAll(key, values);
        } catch (Exception e) {
            log.warn("Redis rPush 失败, key={}", key, e);
            return 0L;
        }
    }

    public String lPop(String key) {
        try {
            return redisTemplate.opsForList().leftPop(key);
        } catch (Exception e) {
            log.warn("Redis lPop 失败, key={}", key, e);
            return null;
        }
    }

    public String rPop(String key) {
        try {
            return redisTemplate.opsForList().rightPop(key);
        } catch (Exception e) {
            log.warn("Redis rPop 失败, key={}", key, e);
            return null;
        }
    }

    public List<String> lRange(String key, long start, long end) {
        try {
            List<String> list = redisTemplate.opsForList().range(key, start, end);
            return list == null ? Collections.emptyList() : list;
        } catch (Exception e) {
            log.warn("Redis lRange 失败, key={}", key, e);
            return Collections.emptyList();
        }
    }

    public Long lSize(String key) {
        try {
            return redisTemplate.opsForList().size(key);
        } catch (Exception e) {
            log.warn("Redis lSize 失败, key={}", key, e);
            return 0L;
        }
    }

    public void lTrim(String key, long start, long end) {
        try {
            redisTemplate.opsForList().trim(key, start, end);
        } catch (Exception e) {
            log.warn("Redis lTrim 失败, key={}", key, e);
        }
    }

    // ==================== Set ====================

    public Long sAdd(String key, String... values) {
        if (values == null || values.length == 0) {
            return 0L;
        }
        try {
            return redisTemplate.opsForSet().add(key, values);
        } catch (Exception e) {
            log.warn("Redis sAdd 失败, key={}", key, e);
            return 0L;
        }
    }

    public Set<String> sMembers(String key) {
        try {
            Set<String> set = redisTemplate.opsForSet().members(key);
            return set == null ? Collections.emptySet() : set;
        } catch (Exception e) {
            log.warn("Redis sMembers 失败, key={}", key, e);
            return Collections.emptySet();
        }
    }

    public Boolean sIsMember(String key, String value) {
        try {
            return redisTemplate.opsForSet().isMember(key, value);
        } catch (Exception e) {
            log.warn("Redis sIsMember 失败, key={}", key, e);
            return false;
        }
    }

    public Long sRemove(String key, Object... values) {
        if (values == null || values.length == 0) {
            return 0L;
        }
        try {
            return redisTemplate.opsForSet().remove(key, values);
        } catch (Exception e) {
            log.warn("Redis sRemove 失败, key={}", key, e);
            return 0L;
        }
    }

    public Long sSize(String key) {
        try {
            return redisTemplate.opsForSet().size(key);
        } catch (Exception e) {
            log.warn("Redis sSize 失败, key={}", key, e);
            return 0L;
        }
    }

    // ==================== ZSet ====================

    public Boolean zAdd(String key, String value, double score) {
        try {
            return redisTemplate.opsForZSet().add(key, value, score);
        } catch (Exception e) {
            log.warn("Redis zAdd 失败, key={}, value={}", key, value, e);
            return false;
        }
    }

    public Set<String> zRange(String key, long start, long end) {
        try {
            Set<String> set = redisTemplate.opsForZSet().range(key, start, end);
            return set == null ? Collections.emptySet() : set;
        } catch (Exception e) {
            log.warn("Redis zRange 失败, key={}", key, e);
            return Collections.emptySet();
        }
    }

    public Set<ZSetOperations.TypedTuple<String>> zRangeWithScores(String key, long start, long end) {
        try {
            Set<ZSetOperations.TypedTuple<String>> set = redisTemplate.opsForZSet().rangeWithScores(key, start, end);
            return set == null ? Collections.emptySet() : set;
        } catch (Exception e) {
            log.warn("Redis zRangeWithScores 失败, key={}", key, e);
            return Collections.emptySet();
        }
    }

    public Long zRemove(String key, Object... values) {
        if (values == null || values.length == 0) {
            return 0L;
        }
        try {
            return redisTemplate.opsForZSet().remove(key, values);
        } catch (Exception e) {
            log.warn("Redis zRemove 失败, key={}", key, e);
            return 0L;
        }
    }

    public Double zScore(String key, String value) {
        try {
            return redisTemplate.opsForZSet().score(key, value);
        } catch (Exception e) {
            log.warn("Redis zScore 失败, key={}, value={}", key, value, e);
            return null;
        }
    }

    public Long zRank(String key, String value) {
        try {
            return redisTemplate.opsForZSet().rank(key, value);
        } catch (Exception e) {
            log.warn("Redis zRank 失败, key={}, value={}", key, value, e);
            return null;
        }
    }

    public Long zSize(String key) {
        try {
            return redisTemplate.opsForZSet().size(key);
        } catch (Exception e) {
            log.warn("Redis zSize 失败, key={}", key, e);
            return 0L;
        }
    }
}

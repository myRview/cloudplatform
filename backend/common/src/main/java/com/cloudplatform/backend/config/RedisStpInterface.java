package com.cloudplatform.backend.config;

import cn.dev33.satoken.stp.StpInterface;
import com.cloudplatform.backend.cache.UserAuthCache;
import com.cloudplatform.backend.cache.UserAuthCacheLoader;
import com.cloudplatform.backend.cache.UserAuthInfo;
import com.cloudplatform.backend.enums.RoleCode;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Sa-Token 统一权限数据源：以 Redis 中的用户鉴权信息为准。
 *
 * <p>{@code @SaCheckRole} / {@code @SaCheckPermission} / {@code StpUtil.hasRole}
 * 全部通过本类读取 {@code rbac:user:auth:{userId}}，user 与 agent 等各服务行为一致。
 *
 * <p>缓存未命中时，若当前服务注册了 {@link UserAuthCacheLoader}（user 模块），
 * 则回源数据库并回填 Redis；否则返回空集合，容错且不误放行。
 */
@Component
public class RedisStpInterface implements StpInterface {

    private final UserAuthCache userAuthCache;
    private final ObjectProvider<UserAuthCacheLoader> cacheLoaderProvider;

    public RedisStpInterface(UserAuthCache userAuthCache,
                             ObjectProvider<UserAuthCacheLoader> cacheLoaderProvider) {
        this.userAuthCache = userAuthCache;
        this.cacheLoaderProvider = cacheLoaderProvider;
    }

    /**
     * 获取用户鉴权信息：Redis 缓存优先，未命中时按需回源并回填。
     */
    public Optional<UserAuthInfo> resolve(Integer userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Optional<UserAuthInfo> cached = userAuthCache.get(userId);
        if (cached.isPresent()) {
            return cached;
        }
        UserAuthCacheLoader loader = cacheLoaderProvider.getIfAvailable();
        if (loader == null) {
            return Optional.empty();
        }
        Optional<UserAuthInfo> loaded = loader.load(userId);
        loaded.ifPresent(userAuthCache::put);
        return loaded;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Optional<UserAuthInfo> info = resolve(toUserId(loginId));
        if (info.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> codes = new LinkedHashSet<>(nullToEmpty(info.get().getPermissions()));
        // 管理员短路兜底：即使缓存中仅存角色码，也保证通配符权限生效
        if (nullToEmpty(info.get().getRoles()).contains(RoleCode.ADMIN_CODE)) {
            codes.add("*");
        }
        return new ArrayList<>(codes);
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return resolve(toUserId(loginId))
                .map(info -> new ArrayList<>(nullToEmpty(info.getRoles())))
                .orElseGet(ArrayList::new);
    }

    private Integer toUserId(Object loginId) {
        if (loginId == null) {
            return null;
        }
        try {
            return Integer.valueOf(loginId.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private List<String> nullToEmpty(List<String> list) {
        return list == null ? List.of() : list;
    }
}

package com.cloudplatform.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudplatform.backend.cache.UserAuthCache;
import com.cloudplatform.backend.cache.UserAuthCacheLoader;
import com.cloudplatform.backend.cache.UserAuthInfo;
import com.cloudplatform.backend.entity.UserRoleEntity;
import com.cloudplatform.backend.mapper.UserRoleMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Redis 用户鉴权缓存同步服务。
 *
 * <p>所有刷新/清理操作均在事务提交后执行，避免事务回滚造成脏缓存，
 * 也保证提交后再读库能拿到最新角色与权限。
 */
@Service
public class UserAuthCacheService {

    private static final Logger log = LoggerFactory.getLogger(UserAuthCacheService.class);

    @Autowired
    private UserAuthCache userAuthCache;

    @Autowired
    private UserAuthCacheLoader userAuthCacheLoader;

    @Autowired
    private UserRoleMapper userRoleMapper;

    /** 事务提交后按数据库最新状态重建单个用户的 Redis 鉴权缓存 */
    public void refresh(Integer userId) {
        if (userId == null) {
            return;
        }
        UserAuthCache.runAfterCommit(() -> {
            Optional<UserAuthInfo> info = userAuthCacheLoader.load(userId);
            info.ifPresentOrElse(userAuthCache::put, () -> userAuthCache.evict(userId));
            log.debug("已同步用户鉴权缓存, userId={}, hit={}", userId, info.isPresent());
        });
    }

    /** 批量刷新指定用户 */
    public void refreshUsers(Collection<Integer> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        userIds.stream().distinct().forEach(this::refresh);
    }

    /** 刷新拥有指定角色的全部用户（角色授权、角色权限分配、角色状态变更时调用） */
    public void refreshByRoleId(Integer roleId) {
        if (roleId == null) {
            return;
        }
        UserAuthCache.runAfterCommit(() -> {
            List<Integer> userIds = userRoleMapper.selectList(new LambdaQueryWrapper<UserRoleEntity>()
                            .select(UserRoleEntity::getUserId)
                            .eq(UserRoleEntity::getRoleId, roleId))
                    .stream().map(UserRoleEntity::getUserId).collect(Collectors.toList());
            refreshUsers(userIds);
        });
    }

    /** 清理全部用户鉴权缓存（权限定义变更后，下次鉴权按需回源重建） */
    public void evictAll() {
        UserAuthCache.runAfterCommit(userAuthCache::evictAll);
    }
}

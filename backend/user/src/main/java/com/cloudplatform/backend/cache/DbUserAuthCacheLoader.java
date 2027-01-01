package com.cloudplatform.backend.cache;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudplatform.backend.entity.PermissionEntity;
import com.cloudplatform.backend.entity.RoleEntity;
import com.cloudplatform.backend.entity.RolePermissionEntity;
import com.cloudplatform.backend.entity.UserEntity;
import com.cloudplatform.backend.entity.UserPermissionEntity;
import com.cloudplatform.backend.entity.UserRoleEntity;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.enums.UserStatus;
import com.cloudplatform.backend.loader.UserAuthCacheLoader;
import com.cloudplatform.backend.mapper.PermissionMapper;
import com.cloudplatform.backend.mapper.RoleMapper;
import com.cloudplatform.backend.mapper.RolePermissionMapper;
import com.cloudplatform.backend.mapper.UserMapper;
import com.cloudplatform.backend.mapper.UserPermissionMapper;
import com.cloudplatform.backend.mapper.UserRoleMapper;
import com.cloudplatform.backend.vo.UserAuthInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户鉴权缓存的数据库回源实现（仅 user 模块提供）。
 *
 * <p>直接基于 Mapper 与角色权限缓存构建鉴权信息，不依赖 RoleService / UserPermissionService，
 * 避免与 {@code UserAuthCacheService} 形成循环依赖；写入 Redis 由 {@link UserAuthCache} 统一完成。
 */
@Component
public class DbUserAuthCacheLoader implements UserAuthCacheLoader {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private UserRoleMapper userRoleMapper;

    @Autowired
    private RoleMapper roleMapper;

    @Autowired
    private RolePermissionMapper rolePermissionMapper;

    @Autowired
    private UserPermissionMapper userPermissionMapper;

    @Autowired
    private PermissionMapper permissionMapper;

    @Autowired
    private RolePermissionCache rolePermissionCache;

    @Override
    public Optional<UserAuthInfo> load(Integer userId) {
        if (userId == null) {
            return Optional.empty();
        }
        UserEntity user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(UserStatus.enabled.getCode()).equals(user.getStatus())) {
            return Optional.empty();
        }

        // 只取启用状态的角色，与 RoleService.listRolesByUserId 保持一致
        List<Integer> roleIds = userRoleMapper.selectList(new LambdaQueryWrapper<UserRoleEntity>()
                        .select(UserRoleEntity::getRoleId)
                        .eq(UserRoleEntity::getUserId, userId))
                .stream().map(UserRoleEntity::getRoleId).collect(Collectors.toList());
        List<RoleEntity> enabledRoles = roleIds.isEmpty() ? List.of() : roleMapper.selectList(
                new LambdaQueryWrapper<RoleEntity>()
                        .in(RoleEntity::getId, roleIds)
                        .eq(RoleEntity::getStatus, UserStatus.enabled.getCode()));
        List<Integer> enabledRoleIds = enabledRoles.stream()
                .map(RoleEntity::getId).collect(Collectors.toList());
        List<String> roles = enabledRoles.stream()
                .map(RoleEntity::getCode).collect(Collectors.toList());

        Set<String> permissions = new LinkedHashSet<>();
        if (roles.contains(RoleCode.ADMIN_CODE)) {
            // 管理员短路：通配符 + 全部启用权限码（供前端回显）
            permissions.add("*");
            permissions.addAll(rolePermissionCache.getEnabledCodes().orElseGet(() -> {
                List<String> dbCodes = permissionMapper.selectList(new LambdaQueryWrapper<PermissionEntity>()
                                .eq(PermissionEntity::getStatus, UserStatus.enabled.getCode()))
                        .stream().map(PermissionEntity::getCode).collect(Collectors.toList());
                rolePermissionCache.putEnabledCodes(dbCodes);
                return dbCodes;
            }));
        } else {
            // 普通用户权限 = 用户级单独配置 ∪ 所属角色权限（与 UserPermissionServiceImpl 一致）
            Set<Integer> permissionIds = new LinkedHashSet<>();
            userPermissionMapper.selectList(new LambdaQueryWrapper<UserPermissionEntity>()
                            .select(UserPermissionEntity::getPermissionId)
                            .eq(UserPermissionEntity::getUserId, userId))
                    .forEach(item -> permissionIds.add(item.getPermissionId()));
            if (!enabledRoleIds.isEmpty()) {
                rolePermissionMapper.selectList(new LambdaQueryWrapper<RolePermissionEntity>()
                                .select(RolePermissionEntity::getPermissionId)
                                .in(RolePermissionEntity::getRoleId, enabledRoleIds))
                        .forEach(item -> permissionIds.add(item.getPermissionId()));
            }
            if (!permissionIds.isEmpty()) {
                permissionMapper.selectList(new LambdaQueryWrapper<PermissionEntity>()
                                .in(PermissionEntity::getId, permissionIds)
                                .eq(PermissionEntity::getStatus, UserStatus.enabled.getCode()))
                        .stream().map(PermissionEntity::getCode).forEach(permissions::add);
            }
        }

        return Optional.of(new UserAuthInfo(userId, user.getUsername(),
                new ArrayList<>(roles), new ArrayList<>(permissions), null));
    }
}

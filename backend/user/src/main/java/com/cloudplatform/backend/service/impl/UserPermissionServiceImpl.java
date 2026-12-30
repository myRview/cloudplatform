package com.cloudplatform.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.entity.PermissionEntity;
import com.cloudplatform.backend.entity.RoleEntity;
import com.cloudplatform.backend.entity.UserEntity;
import com.cloudplatform.backend.entity.UserPermissionEntity;
import com.cloudplatform.backend.entity.UserRoleEntity;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.enums.UserStatus;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.PermissionMapper;
import com.cloudplatform.backend.mapper.RoleMapper;
import com.cloudplatform.backend.mapper.UserMapper;
import com.cloudplatform.backend.mapper.UserPermissionMapper;
import com.cloudplatform.backend.mapper.UserRoleMapper;
import com.cloudplatform.backend.service.RoleService;
import com.cloudplatform.backend.service.UserAuthCacheService;
import com.cloudplatform.backend.service.UserPermissionService;
import com.cloudplatform.backend.vo.LoginUserVO;
import com.cloudplatform.backend.vo.PermissionVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户权限关联服务实现。
 *
 * <p>RBAC 权限来源：管理员角色直接放行全部权限；普通用户权限 =
 * 所属角色配置的权限 ∪ 用户级单独配置的权限。
 */
@Service
public class UserPermissionServiceImpl extends ServiceImpl<UserPermissionMapper, UserPermissionEntity> implements UserPermissionService {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private PermissionMapper permissionMapper;

    @Autowired
    private RoleMapper roleMapper;

    @Autowired
    private UserRoleMapper userRoleMapper;

    @Autowired
    private RoleService roleService;

    @Autowired
    private UserAuthCacheService userAuthCacheService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assign(Integer userId, List<Integer> permissionIds) {
        if (userMapper.selectById(userId) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        List<Integer> ids = permissionIds == null
                ? Collections.emptyList()
                : permissionIds.stream().distinct().collect(Collectors.toList());
        if (!ids.isEmpty()) {
            long count = permissionMapper.selectCount(new LambdaQueryWrapper<PermissionEntity>()
                    .in(PermissionEntity::getId, ids));
            if (count != ids.size()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "存在无效的权限 ID");
            }
        }
        remove(new LambdaQueryWrapper<UserPermissionEntity>()
                .eq(UserPermissionEntity::getUserId, userId));
        ids.forEach(pid -> {
            UserPermissionEntity relation = new UserPermissionEntity();
            relation.setUserId(userId);
            relation.setPermissionId(pid);
            save(relation);
        });
        userAuthCacheService.refresh(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revoke(Integer userId, Integer permissionId) {
        remove(new LambdaQueryWrapper<UserPermissionEntity>()
                .eq(UserPermissionEntity::getUserId, userId)
                .eq(UserPermissionEntity::getPermissionId, permissionId));
        userAuthCacheService.refresh(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clear(Integer userId) {
        remove(new LambdaQueryWrapper<UserPermissionEntity>()
                .eq(UserPermissionEntity::getUserId, userId));
        userAuthCacheService.refresh(userId);
    }

    @Override
    public List<PermissionVO> listPermissionsByUserId(Integer userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        // 管理员拥有全部权限
        if (isAdmin(userId)) {
            return permissionMapper.selectList(new LambdaQueryWrapper<PermissionEntity>()
                            .orderByAsc(PermissionEntity::getId))
                    .stream().map(this::toVO).collect(Collectors.toList());
        }
        Set<Integer> permissionIds = new LinkedHashSet<>(listUserPermissionIds(userId));
        // 合并用户角色权限
        roleService.listRolesByUserId(userId).forEach(role ->
                permissionIds.addAll(listRolePermissionIds(role.getId())));
        if (permissionIds.isEmpty()) {
            return Collections.emptyList();
        }
        return permissionMapper.selectList(new LambdaQueryWrapper<PermissionEntity>()
                        .in(PermissionEntity::getId, permissionIds)
                        .eq(PermissionEntity::getStatus, UserStatus.enabled.getCode())
                        .orderByAsc(PermissionEntity::getId))
                .stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public boolean hasPermission(Integer userId, String code) {
        if (userId == null || code == null || code.isBlank()) {
            return false;
        }
        // 管理员短路：拥有系统全部权限
        if (isAdmin(userId)) {
            return true;
        }
        Set<Integer> permissionIds = new LinkedHashSet<>(listUserPermissionIds(userId));
        roleService.listRolesByUserId(userId).forEach(role ->
                permissionIds.addAll(listRolePermissionIds(role.getId())));
        if (permissionIds.isEmpty()) {
            return false;
        }
        Long count = permissionMapper.selectCount(new LambdaQueryWrapper<PermissionEntity>()
                .in(PermissionEntity::getId, permissionIds)
                .eq(PermissionEntity::getCode, code)
                .eq(PermissionEntity::getStatus, UserStatus.enabled.getCode()));
        return count != null && count > 0;
    }

    @Override
    public boolean hasPermission(String code) {
        // 当前上下文由拦截器从 Redis 鉴权缓存构建，避免业务层再次查库
        LoginUserVO currentUser = LoginUserContext.getCurrentUser();
        if (currentUser == null || code == null || code.isBlank()) {
            return false;
        }
        List<String> permissions = currentUser.getPermissions();
        return permissions != null && (permissions.contains("*") || permissions.contains(code));
    }

    /** 判断用户是否拥有管理员角色 */
    private boolean isAdmin(Integer userId) {
        RoleEntity adminRole = roleMapper.selectOne(new LambdaQueryWrapper<RoleEntity>()
                .eq(RoleEntity::getCode, RoleCode.ADMIN.getCode()));
        if (adminRole == null) {
            return false;
        }
        return userRoleMapper.selectCount(new LambdaQueryWrapper<UserRoleEntity>()
                .eq(UserRoleEntity::getUserId, userId)
                .eq(UserRoleEntity::getRoleId, adminRole.getId())) > 0;
    }

    private List<Integer> listUserPermissionIds(Integer userId) {
        return list(new LambdaQueryWrapper<UserPermissionEntity>()
                        .select(UserPermissionEntity::getPermissionId)
                        .eq(UserPermissionEntity::getUserId, userId))
                .stream().map(UserPermissionEntity::getPermissionId).collect(Collectors.toList());
    }

    private List<Integer> listRolePermissionIds(Integer roleId) {
        return roleService.listPermissionsByRoleId(roleId).stream()
                .map(PermissionVO::getId).collect(Collectors.toList());
    }

    private PermissionVO toVO(PermissionEntity entity) {
        return PermissionVO.of(entity.getId(), entity.getName(), entity.getCode(), entity.getType(),
                entity.getParentId(), entity.getPath(), entity.getDescription(), entity.getStatus(),
                entity.getCreateTime());
    }
}

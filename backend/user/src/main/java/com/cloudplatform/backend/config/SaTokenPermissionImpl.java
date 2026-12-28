package com.cloudplatform.backend.config;

import cn.dev33.satoken.stp.StpInterface;
import com.cloudplatform.backend.cache.RolePermissionCache;
import com.cloudplatform.backend.entity.PermissionEntity;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.enums.UserStatus;
import com.cloudplatform.backend.mapper.PermissionMapper;
import com.cloudplatform.backend.service.RoleService;
import com.cloudplatform.backend.service.UserPermissionService;
import com.cloudplatform.backend.vo.PermissionVO;
import com.cloudplatform.backend.vo.RoleVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Sa-Token 权限数据源：直接对接现有 RBAC 表。
 *
 * <p>角色码来自 c_role / c_user_role；权限码 = 角色权限(c_role_permission) ∪ 用户权限(c_user_permission)。
 * 管理员角色短路拥有通配符权限 "*"，可通过 @SaCheckPermission 任意权限码校验。
 */
@Component
public class SaTokenPermissionImpl implements StpInterface {

    @Autowired
    private RoleService roleService;

    @Autowired
    private UserPermissionService userPermissionService;

    @Autowired
    private PermissionMapper permissionMapper;

    @Autowired
    private RolePermissionCache rolePermissionCache;

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Integer userId = toUserId(loginId);
        Set<String> codes = new LinkedHashSet<>();
        if (roleService.hasRole(userId, RoleCode.ADMIN.getCode())) {
            // 管理员短路：通配符匹配所有权限，同时返回全部启用权限码便于前端展示（走缓存）
            codes.add("*");
            codes.addAll(rolePermissionCache.getEnabledCodes().orElseGet(() -> {
                List<String> dbCodes = permissionMapper.selectList(new LambdaQueryWrapper<PermissionEntity>()
                                .eq(PermissionEntity::getStatus, UserStatus.enabled.getCode()))
                        .stream().map(PermissionEntity::getCode).collect(Collectors.toList());
                rolePermissionCache.putEnabledCodes(dbCodes);
                return dbCodes;
            }));
            return new ArrayList<>(codes);
        }
        userPermissionService.listPermissionsByUserId(userId).stream()
                .map(PermissionVO::getCode)
                .forEach(codes::add);
        return new ArrayList<>(codes);
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Integer userId = toUserId(loginId);
        return roleService.listRolesByUserId(userId).stream()
                .map(RoleVO::getCode)
                .collect(Collectors.toList());
    }

    private Integer toUserId(Object loginId) {
        if (loginId == null) {
            return null;
        }
        return Integer.valueOf(loginId.toString());
    }
}

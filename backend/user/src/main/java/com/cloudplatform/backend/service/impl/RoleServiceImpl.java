package com.cloudplatform.backend.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cloudplatform.backend.cache.RolePermissionCache;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.dto.RoleCreateRequest;
import com.cloudplatform.backend.dto.RoleUpdateRequest;
import com.cloudplatform.backend.entity.PermissionEntity;
import com.cloudplatform.backend.entity.RoleEntity;
import com.cloudplatform.backend.entity.RolePermissionEntity;
import com.cloudplatform.backend.entity.UserRoleEntity;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.enums.UserStatus;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.PermissionMapper;
import com.cloudplatform.backend.mapper.RoleMapper;
import com.cloudplatform.backend.mapper.RolePermissionMapper;
import com.cloudplatform.backend.mapper.UserRoleMapper;
import com.cloudplatform.backend.service.RoleService;
import com.cloudplatform.backend.service.UserAuthCacheService;
import com.cloudplatform.backend.vo.LoginUserVO;
import com.cloudplatform.backend.vo.PermissionVO;
import com.cloudplatform.backend.vo.RoleVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 角色服务实现。
 */
@Service
public class RoleServiceImpl extends ServiceImpl<RoleMapper, RoleEntity> implements RoleService {

    @Autowired
    private UserRoleMapper userRoleMapper;

    @Autowired
    private RolePermissionMapper rolePermissionMapper;

    @Autowired
    private PermissionMapper permissionMapper;

    @Autowired
    private RolePermissionCache rolePermissionCache;

    @Autowired
    private UserAuthCacheService userAuthCacheService;

    @Override
    public RoleVO create(RoleCreateRequest request) {
        if (exists(new LambdaQueryWrapper<RoleEntity>().eq(RoleEntity::getCode, request.getCode()))) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "角色标识已存在");
        }
        RoleEntity entity = new RoleEntity();
        entity.setName(request.getName());
        entity.setCode(request.getCode());
        entity.setDescription(request.getDescription());
        entity.setStatus(request.getStatus() == null ? UserStatus.enabled.getCode() : request.getStatus());
        save(entity);
        return toVO(entity);
    }

    @Override
    public RoleVO update(Integer id, RoleUpdateRequest request) {
        RoleEntity existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        }
        // 内置 ADMIN 角色不允许禁用，避免系统失去管理员入口
        if (RoleCode.isAdmin(existing.getCode()) && request.getStatus() != null
                && request.getStatus() != UserStatus.enabled.getCode()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "管理员角色不可禁用");
        }
        RoleEntity entity = new RoleEntity();
        entity.setId(id);
        entity.setName(request.getName());
        entity.setDescription(request.getDescription());
        entity.setStatus(request.getStatus());
        updateById(entity);
        if (request.getStatus() != null) {
            // 角色启用/禁用会改变所属用户的角色列表，同步刷新 Redis 鉴权缓存
            userAuthCacheService.refreshByRoleId(id);
        }
        return toVO(getById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Integer id) {
        RoleEntity role = getById(id);
        if (role == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        }
        if (RoleCode.isAdmin(role.getCode()) || RoleCode.USER.getCode().equals(role.getCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "系统内置角色不可删除");
        }
        // 删除关联关系前先记录受影响用户，避免事务提交后查不到旧绑定
        List<Integer> affectedUserIds = userRoleMapper.selectList(new LambdaQueryWrapper<UserRoleEntity>()
                        .select(UserRoleEntity::getUserId)
                        .eq(UserRoleEntity::getRoleId, id))
                .stream().map(UserRoleEntity::getUserId).collect(Collectors.toList());
        userRoleMapper.delete(new LambdaQueryWrapper<UserRoleEntity>()
                .eq(UserRoleEntity::getRoleId, id));
        rolePermissionMapper.delete(new LambdaQueryWrapper<RolePermissionEntity>()
                .eq(RolePermissionEntity::getRoleId, id));
        removeById(id);
        RolePermissionCache.runAfterCommit(() -> rolePermissionCache.evictRolePermissions(id));
        userAuthCacheService.refreshUsers(affectedUserIds);
    }

    @Override
    public RoleVO getOrThrow(Integer id) {
        RoleEntity entity = getById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        }
        return toVO(entity);
    }

    @Override
    public RoleEntity getByCode(String code) {
        if (StrUtil.isBlank(code)) {
            return null;
        }
        return getOne(new LambdaQueryWrapper<RoleEntity>().eq(RoleEntity::getCode, code));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoleEntity getOrInitRole(String code, String name, String description) {
        RoleEntity role = getByCode(code);
        if (role != null) {
            return role;
        }
        // 懒初始化内置角色，避免强依赖 SQL 预置数据
        role = new RoleEntity();
        role.setCode(code);
        role.setName(name);
        role.setDescription(description);
        role.setStatus(UserStatus.enabled.getCode());
        save(role);
        return role;
    }

    @Override
    public IPage<RoleVO> page(long current, long size, String keyword) {
        LambdaQueryWrapper<RoleEntity> wrapper = new LambdaQueryWrapper<RoleEntity>()
                .and(StrUtil.isNotBlank(keyword), w -> w
                        .like(RoleEntity::getName, keyword)
                        .or()
                        .like(RoleEntity::getCode, keyword))
                .orderByAsc(RoleEntity::getId);
        Page<RoleEntity> page = page(Page.of(current, size), wrapper);
        Page<RoleVO> voPage = new Page<>();
        voPage.setCurrent(page.getCurrent());
        voPage.setSize(page.getSize());
        voPage.setTotal(page.getTotal());
        voPage.setRecords(page.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        return voPage;
    }

    @Override
    public List<RoleVO> listAll() {
        return list(new LambdaQueryWrapper<RoleEntity>().orderByAsc(RoleEntity::getId))
                .stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public List<RoleVO> listRolesByUserId(Integer userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        List<Integer> roleIds = userRoleMapper.selectList(new LambdaQueryWrapper<UserRoleEntity>()
                        .select(UserRoleEntity::getRoleId)
                        .eq(UserRoleEntity::getUserId, userId))
                .stream().map(UserRoleEntity::getRoleId).collect(Collectors.toList());
        if (roleIds.isEmpty()) {
            return Collections.emptyList();
        }
        return listByIds(roleIds).stream()
                .filter(r -> Integer.valueOf(UserStatus.enabled.getCode()).equals(r.getStatus()))
                .map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public boolean hasRole(Integer userId, String roleCode) {
        if (userId == null || StrUtil.isBlank(roleCode)) {
            return false;
        }
        RoleEntity role = getByCode(roleCode);
        if (role == null) {
            return false;
        }
        return userRoleMapper.selectCount(new LambdaQueryWrapper<UserRoleEntity>()
                .eq(UserRoleEntity::getUserId, userId)
                .eq(UserRoleEntity::getRoleId, role.getId())) > 0;
    }

    @Override
    public boolean hasRole(String roleCode) {
        // 当前上下文由拦截器从 Redis 鉴权缓存构建，避免业务层再次查库
        LoginUserVO currentUser = LoginUserContext.getCurrentUser();
        return currentUser != null && currentUser.getRoles() != null
                && currentUser.getRoles().contains(roleCode);
    }

    @Override
    public List<PermissionVO> listPermissionsByRoleId(Integer roleId) {
        if (roleId == null) {
            return Collections.emptyList();
        }
        // 缓存优先：命中直接返回，未命中回源数据库并回填（空列表也缓存，避免缓存穿透）
        Optional<List<PermissionVO>> cached = rolePermissionCache.getRolePermissions(roleId);
        if (cached.isPresent()) {
            return cached.get();
        }
        List<PermissionVO> permissions = listPermissionsByRoleIdFromDb(roleId);
        rolePermissionCache.putRolePermissions(roleId, permissions);
        return permissions;
    }

    /** 直接从数据库读取角色权限（缓存回源与更新后刷新共用） */
    private List<PermissionVO> listPermissionsByRoleIdFromDb(Integer roleId) {
        List<Integer> permissionIds = rolePermissionMapper.selectList(new LambdaQueryWrapper<RolePermissionEntity>()
                        .select(RolePermissionEntity::getPermissionId)
                        .eq(RolePermissionEntity::getRoleId, roleId))
                .stream().map(RolePermissionEntity::getPermissionId).collect(Collectors.toList());
        if (permissionIds.isEmpty()) {
            return Collections.emptyList();
        }
        return permissionMapper.selectList(new LambdaQueryWrapper<PermissionEntity>()
                        .in(PermissionEntity::getId, permissionIds)
                        .eq(PermissionEntity::getStatus, UserStatus.enabled.getCode())
                        .orderByAsc(PermissionEntity::getId))
                .stream().map(this::toPermissionVO).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignPermissions(Integer roleId, List<Integer> permissionIds) {
        getOrThrow(roleId);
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
        rolePermissionMapper.delete(new LambdaQueryWrapper<RolePermissionEntity>()
                .eq(RolePermissionEntity::getRoleId, roleId));
        if (!ids.isEmpty()) {
            ids.forEach(pid -> {
                RolePermissionEntity rp = new RolePermissionEntity();
                rp.setRoleId(roleId);
                rp.setPermissionId(pid);
                rolePermissionMapper.insert(rp);
            });
        }
        // 事务提交后同步刷新角色权限缓存及该角色下所有用户的 Redis 鉴权缓存
        RolePermissionCache.runAfterCommit(() ->
                rolePermissionCache.putRolePermissions(roleId, listPermissionsByRoleIdFromDb(roleId)));
        userAuthCacheService.refreshByRoleId(roleId);
    }

    private RoleVO toVO(RoleEntity entity) {
        return RoleVO.of(entity.getId(), entity.getName(), entity.getCode(), entity.getDescription(),
                entity.getStatus(), entity.getCreateTime());
    }

    private PermissionVO toPermissionVO(PermissionEntity entity) {
        return PermissionVO.of(entity.getId(), entity.getName(), entity.getCode(), entity.getType(),
                entity.getParentId(), entity.getPath(), entity.getDescription(), entity.getStatus(),
                entity.getCreateTime());
    }
}

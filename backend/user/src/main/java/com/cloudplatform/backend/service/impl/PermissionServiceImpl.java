package com.cloudplatform.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cloudplatform.backend.cache.RolePermissionCache;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.dto.PermissionCreateRequest;
import com.cloudplatform.backend.dto.PermissionUpdateRequest;
import com.cloudplatform.backend.entity.PermissionEntity;
import com.cloudplatform.backend.entity.RolePermissionEntity;
import com.cloudplatform.backend.entity.UserPermissionEntity;
import com.cloudplatform.backend.enums.PermissionType;
import com.cloudplatform.backend.enums.UserStatus;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.PermissionMapper;
import com.cloudplatform.backend.mapper.RolePermissionMapper;
import com.cloudplatform.backend.service.PermissionService;
import com.cloudplatform.backend.service.UserAuthCacheService;
import com.cloudplatform.backend.service.UserPermissionService;
import com.cloudplatform.backend.vo.PermissionVO;
import cn.hutool.core.util.StrUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 权限服务实现。
 */
@Service
public class PermissionServiceImpl extends ServiceImpl<PermissionMapper, PermissionEntity> implements PermissionService {

    @Autowired
    private UserPermissionService userPermissionService;

    @Autowired
    private RolePermissionMapper rolePermissionMapper;

    @Autowired
    private RolePermissionCache rolePermissionCache;

    @Autowired
    private UserAuthCacheService userAuthCacheService;

    @Override
    public PermissionVO create(PermissionCreateRequest request) {
        // 权限标识唯一性校验（表建唯一索引，这里做业务层兜底并给出友好提示）
        if (exists(new LambdaQueryWrapper<PermissionEntity>()
                .eq(PermissionEntity::getCode, request.getCode()))) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "权限标识已存在");
        }
        validateType(request.getType());

        PermissionEntity entity = new PermissionEntity();
        entity.setName(request.getName());
        entity.setCode(request.getCode());
        entity.setType(request.getType() == null ? PermissionType.api.getCode() : request.getType());
        entity.setParentId(request.getParentId() == null ? 0 : request.getParentId());
        entity.setPath(request.getPath());
        entity.setDescription(request.getDescription());
        entity.setStatus(request.getStatus() == null ? UserStatus.enabled.getCode() : request.getStatus());
        save(entity);
        RolePermissionCache.runAfterCommit(rolePermissionCache::evictEnabledCodes);
        userAuthCacheService.evictAll();
        return toVO(entity);
    }

    @Override
    public PermissionVO update(Integer id, PermissionUpdateRequest request) {
        PermissionEntity existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "权限不存在");
        }
        if (StrUtil.isNotBlank(request.getCode()) && !request.getCode().equals(existing.getCode())) {
            if (exists(new LambdaQueryWrapper<PermissionEntity>()
                    .eq(PermissionEntity::getCode, request.getCode()))) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "权限标识已存在");
            }
        }
        validateType(request.getType());

        PermissionEntity entity = new PermissionEntity();
        entity.setId(id);
        entity.setName(request.getName());
        entity.setCode(request.getCode());
        entity.setType(request.getType());
        entity.setParentId(request.getParentId());
        entity.setPath(request.getPath());
        entity.setDescription(request.getDescription());
        entity.setStatus(request.getStatus());
        updateById(entity);

        // 权限码/状态变更会影响所有角色的权限快照，同步清理相关缓存
        RolePermissionCache.runAfterCommit(() -> {
            rolePermissionCache.evictAllRolePermissions();
            rolePermissionCache.evictEnabledCodes();
        });
        userAuthCacheService.evictAll();
        return toVO(getById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Integer id) {
        getOrThrow(id);
        // 级联清理关联关系，避免产生脏数据
        userPermissionService.remove(new LambdaQueryWrapper<UserPermissionEntity>()
                .eq(UserPermissionEntity::getPermissionId, id));
        rolePermissionMapper.delete(new LambdaQueryWrapper<RolePermissionEntity>()
                .eq(RolePermissionEntity::getPermissionId, id));
        removeById(id);
        RolePermissionCache.runAfterCommit(() -> {
            rolePermissionCache.evictAllRolePermissions();
            rolePermissionCache.evictEnabledCodes();
        });
        userAuthCacheService.evictAll();
    }

    @Override
    public PermissionVO getOrThrow(Integer id) {
        PermissionEntity entity = getById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "权限不存在");
        }
        return toVO(entity);
    }

    @Override
    public IPage<PermissionVO> page(long current, long size, String keyword, Integer type) {
        LambdaQueryWrapper<PermissionEntity> wrapper = new LambdaQueryWrapper<PermissionEntity>()
                .eq(type != null, PermissionEntity::getType, type)
                .and(StrUtil.isNotBlank(keyword), w -> w
                        .like(PermissionEntity::getName, keyword)
                        .or()
                        .like(PermissionEntity::getCode, keyword))
                .orderByAsc(PermissionEntity::getId);
        Page<PermissionEntity> page = page(Page.of(current, size), wrapper);
        Page<PermissionVO> voPage = new Page<>();
        voPage.setCurrent(page.getCurrent());
        voPage.setSize(page.getSize());
        voPage.setTotal(page.getTotal());
        voPage.setRecords(page.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        return voPage;
    }

    @Override
    public List<PermissionVO> listAll() {
        return list(new LambdaQueryWrapper<PermissionEntity>()
                .orderByAsc(PermissionEntity::getId))
                .stream().map(this::toVO).collect(Collectors.toList());
    }

    private void validateType(Integer type) {
        if (type != null && PermissionType.getByCode(type) == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "权限类型不合法");
        }
    }

    private PermissionVO toVO(PermissionEntity entity) {
        return PermissionVO.of(entity.getId(), entity.getName(), entity.getCode(), entity.getType(),
                entity.getParentId(), entity.getPath(), entity.getDescription(), entity.getStatus(),
                entity.getCreateTime());
    }
}

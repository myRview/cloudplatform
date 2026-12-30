package com.cloudplatform.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.entity.RoleEntity;
import com.cloudplatform.backend.entity.UserEntity;
import com.cloudplatform.backend.entity.UserRoleEntity;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.RoleMapper;
import com.cloudplatform.backend.mapper.UserMapper;
import com.cloudplatform.backend.mapper.UserRoleMapper;
import com.cloudplatform.backend.service.UserAuthCacheService;
import com.cloudplatform.backend.service.UserRoleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户角色关联服务实现。
 */
@Service
public class UserRoleServiceImpl extends ServiceImpl<UserRoleMapper, UserRoleEntity> implements UserRoleService {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private RoleMapper roleMapper;

    @Autowired
    private UserAuthCacheService userAuthCacheService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assign(Integer userId, List<Integer> roleIds) {
        if (userMapper.selectById(userId) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        List<Integer> ids = roleIds == null
                ? Collections.emptyList()
                : roleIds.stream().distinct().collect(Collectors.toList());
        if (!ids.isEmpty()) {
            long count = roleMapper.selectCount(new LambdaQueryWrapper<RoleEntity>()
                    .in(RoleEntity::getId, ids));
            if (count != ids.size()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "存在无效的角色 ID");
            }
        }
        remove(new LambdaQueryWrapper<UserRoleEntity>().eq(UserRoleEntity::getUserId, userId));
        ids.forEach(rid -> {
            UserRoleEntity relation = new UserRoleEntity();
            relation.setUserId(userId);
            relation.setRoleId(rid);
            save(relation);
        });
        userAuthCacheService.refresh(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clear(Integer userId) {
        remove(new LambdaQueryWrapper<UserRoleEntity>().eq(UserRoleEntity::getUserId, userId));
        userAuthCacheService.refresh(userId);
    }

    @Override
    public List<Integer> listRoleIdsByUserId(Integer userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return list(new LambdaQueryWrapper<UserRoleEntity>()
                        .select(UserRoleEntity::getRoleId)
                        .eq(UserRoleEntity::getUserId, userId))
                .stream().map(UserRoleEntity::getRoleId).collect(Collectors.toList());
    }
}

package com.cloudplatform.backend.service.impl;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.PhoneUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.dto.*;
import com.cloudplatform.backend.entity.RoleEntity;
import com.cloudplatform.backend.entity.UserEntity;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.enums.UserStatus;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.UserMapper;
import com.cloudplatform.backend.service.RoleService;
import com.cloudplatform.backend.service.UserRoleService;
import com.cloudplatform.backend.service.UserService;
import com.cloudplatform.backend.utils.EmailUtil;
import com.cloudplatform.backend.vo.LoginUserVO;
import com.cloudplatform.backend.vo.UserVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.stream.Collectors;

/**
 * 用户服务实现。
 *
 * <p>MyBatis-Plus 3.5.19 起 IService/ServiceImpl 迁移到 spring 模块，且链式查询
 * 不再提供 count()/page() 等终结方法，终结操作统一由 IRepository 的
 * exists(Wrapper)、page(Page, Wrapper) 等方法提供，故这里显式构造 Wrapper。
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, UserEntity> implements UserService {

    @Autowired
    private LoginUserContext loginUserContext;

    @Autowired
    private RoleService roleService;

    @Autowired
    private UserRoleService userRoleService;

    /**
     * salt 字段 VARCHAR(32)，取 16 位随机串
     */
    private static final int SALT_LENGTH = 16;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO create(UserCreateRequest request) {
        // 用户名唯一性校验（表未建唯一索引，故在业务层兜底）
        LambdaQueryWrapper<UserEntity> wrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, request.getUsername());
        if (exists(wrapper)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "用户名已存在");
        }

        if (StrUtil.isNotBlank(request.getPhone()) && !PhoneUtil.isPhone(request.getPhone())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
        }

        if (StrUtil.isNotBlank(request.getEmail()) && !EmailUtil.isValidEmail(request.getEmail())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
        }

        // 生成盐值并用 SHA-256(明文密码 + 盐) 加密，密文 64 位，满足 password VARCHAR(100)
        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        String encrypted = SecureUtil.sha256(request.getPassword() + salt);

        UserEntity user = new UserEntity();
        user.setUsername(request.getUsername());
        user.setPassword(encrypted);
        user.setSalt(salt);
        user.setStatus(UserStatus.enabled.getCode());
        user.setAvatarUrl(request.getAvatarUrl());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        save(user);

        RoleEntity userRole =
                roleService.getOrInitRole(RoleCode.USER.getCode(), RoleCode.USER.getDescription(), "系统默认普通用户角色");
        userRoleService.assign(user.getId(), Collections.singletonList(userRole.getId()));
        return UserVO.of(user.getId(), user.getUsername(), user.getStatus(), user.getAvatarUrl(), user.getEmail(), user.getPhone(), user.getCreateTime());
    }

    @Override
    public UserVO update(Integer id, UserUpdateRequest request) {
        // 先确认存在，避免 updateById 影响 0 行却返回成功
        getOrThrow(id);

        if (StrUtil.isNotBlank(request.getPhone()) && !PhoneUtil.isPhone(request.getPhone())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
        }

        if (StrUtil.isNotBlank(request.getEmail()) && !EmailUtil.isValidEmail(request.getEmail())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
        }

        UserEntity user = new UserEntity();
        user.setId(id);
        user.setAvatarUrl(request.getAvatarUrl());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        user.setStatus(request.getStatus());
        updateById(user);

        user = getById(id);
        return UserVO.of(user.getId(), user.getUsername(), user.getStatus(), user.getAvatarUrl(), user.getEmail(), user.getPhone(), user.getCreateTime());
    }

    @Override
    public UserVO getOrThrow(Integer id) {
        UserEntity user = getById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        return UserVO.of(user.getId(), user.getUsername(), user.getStatus(), user.getAvatarUrl(), user.getEmail(), user.getPhone(), user.getCreateTime());
    }

    @Override
    public IPage<UserVO> page(long current, long size, String username) {
        LambdaQueryWrapper<UserEntity> wrapper = new LambdaQueryWrapper<UserEntity>()
                .like(StrUtil.isNotBlank(username), UserEntity::getUsername, username);
        Page<UserEntity> page = page(Page.of(current, size), wrapper);
        Page<UserVO> userPage = new Page<>();
        userPage.setCurrent(page.getCurrent());
        userPage.setSize(page.getSize());
        userPage.setTotal(page.getTotal());
        userPage.setRecords(page.getRecords().stream()
                .map(item -> UserVO.of(item.getId(), item.getUsername(),
                        item.getStatus(), item.getAvatarUrl(),
                        item.getEmail(), item.getPhone(), item.getCreateTime())
                ).collect(Collectors.toList()));
        return userPage;
    }

    @Override
    public Boolean updatePassword(PasswordRequest request) {
        UserEntity user = getById(request.getId());
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }

        String encrypted = SecureUtil.sha256(request.getPassword() + user.getSalt());
        if (encrypted.equals(user.getPassword())) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "新密码不能与旧密码相同");
        }
        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        encrypted = SecureUtil.sha256(request.getPassword() + salt);
        UserEntity update = new UserEntity();
        update.setSalt(salt);
        update.setId(request.getId());
        update.setPassword(encrypted);
        return this.updateById(update);
    }


    @Override
    public LoginUserVO login(LoginRequest request) {
        boolean flag = false;
        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<>();
        if (StrUtil.isNotBlank(request.getUsername())) {
            queryWrapper.eq(UserEntity::getUsername, request.getUsername());
            flag = true;
        }
        if (!flag && StrUtil.isNotBlank(request.getEmail())) {
            if (!EmailUtil.isValidEmail(request.getEmail())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
            }
            queryWrapper.eq(UserEntity::getEmail, request.getEmail());
            flag = true;
        }
        if (!flag && StrUtil.isNotBlank(request.getPhone())) {
            if (!PhoneUtil.isPhone(request.getPhone())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
            }
            queryWrapper.eq(UserEntity::getPhone, request.getPhone());
            flag = true;
        }
        if (!flag) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "用户名、邮箱或手机号不能为空");
        }

        UserEntity user = this.getOne(queryWrapper);
        if (user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "账号或密码错误");
        }
        if (!Integer.valueOf(UserStatus.enabled.getCode()).equals(user.getStatus())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "账号已被禁用");
        }

        String sha256 = SecureUtil.sha256(request.getPassword() + user.getSalt());
        if (!user.getPassword().equals(sha256)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "账号或密码错误");
        }
        return loginUserContext.generateToken(user.getId(), user.getUsername());
    }

    @Override
    public void logout(String token) {
        loginUserContext.removeToken(token);
    }


    @Override
    public void register(RegisterRequest request) {
        boolean flag = false;
        LambdaQueryWrapper<UserEntity> queryWrapper = new LambdaQueryWrapper<>();
        if (StrUtil.isNotBlank(request.getUsername())) {
            queryWrapper.eq(UserEntity::getUsername, request.getUsername());
            flag = true;
        }
        if (!flag && StrUtil.isNotBlank(request.getEmail())) {
            if (!EmailUtil.isValidEmail(request.getEmail())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
            }
            queryWrapper.eq(UserEntity::getEmail, request.getEmail());
            flag = true;
        }
        if (!flag && StrUtil.isNotBlank(request.getPhone())) {
            if (!PhoneUtil.isPhone(request.getPhone())) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
            }
            queryWrapper.eq(UserEntity::getPhone, request.getPhone());
            flag = true;
        }
        if (!flag) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "用户名、邮箱或手机号不能为空");
        }
        long count = this.count(queryWrapper);
        if (count > 0) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "用户已存在");
        }


        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        String encrypted = SecureUtil.sha256(request.getPassword() + salt);

        UserEntity userEntity = new UserEntity();
        userEntity.setUsername(request.getUsername());
        userEntity.setEmail(request.getEmail());
        userEntity.setPhone(request.getPhone());
        userEntity.setSalt(salt);
        userEntity.setStatus(UserStatus.enabled.getCode());
        userEntity.setPassword(encrypted);
        boolean save = save(userEntity);
        if (!save) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "用户注册失败");
        }
        // 注册用户默认绑定普通用户角色
        RoleEntity userRole =
                roleService.getOrInitRole(RoleCode.USER.getCode(), RoleCode.USER.getDescription(), "系统默认普通用户角色");
        userRoleService.assign(userEntity.getId(), Collections.singletonList(userRole.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO createAdmin(AdminCreateRequest request) {
        if (StrUtil.isNotBlank(request.getEmail()) && !EmailUtil.isValidEmail(request.getEmail())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "邮箱格式不正确");
        }
        if (StrUtil.isNotBlank(request.getPhone()) && !PhoneUtil.isPhone(request.getPhone())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "手机号格式不正确");
        }
        LambdaQueryWrapper<UserEntity> wrapper = new LambdaQueryWrapper<UserEntity>()
                .eq(UserEntity::getUsername, request.getUsername());
        if (exists(wrapper)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "用户名已存在");
        }

        String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
        String encrypted = SecureUtil.sha256(request.getPassword() + salt);
        UserEntity admin = new UserEntity();
        admin.setUsername(request.getUsername());
        admin.setPassword(encrypted);
        admin.setSalt(salt);
        admin.setStatus(UserStatus.enabled.getCode());
        admin.setEmail(request.getEmail());
        admin.setPhone(request.getPhone());
        save(admin);

        // 绑定管理员角色（拥有系统全部权限）
        RoleEntity adminRole =
                roleService.getOrInitRole(RoleCode.ADMIN.getCode(), RoleCode.ADMIN.getDescription(), "系统默认管理员角色");
        userRoleService.assign(admin.getId(), Collections.singletonList(adminRole.getId()));

        return UserVO.of(admin.getId(), admin.getUsername(), admin.getStatus(),
                admin.getAvatarUrl(), admin.getEmail(), admin.getPhone(), admin.getCreateTime());
    }
}

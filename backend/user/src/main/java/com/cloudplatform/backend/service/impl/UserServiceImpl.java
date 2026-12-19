package com.cloudplatform.backend.service.impl;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.dto.UserCreateRequest;
import com.cloudplatform.backend.dto.UserUpdateRequest;
import com.cloudplatform.backend.entity.User;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.UserMapper;
import com.cloudplatform.backend.service.UserService;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;

/**
 * 用户服务实现。
 *
 * <p>MyBatis-Plus 3.5.19 起 IService/ServiceImpl 迁移到 spring 模块，且链式查询
 * 不再提供 count()/page() 等终结方法，终结操作统一由 IRepository 的
 * exists(Wrapper)、page(Page, Wrapper) 等方法提供，故这里显式构造 Wrapper。
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

	/** 状态：启用 */
	private static final int STATUS_ENABLED = 1;

	/** salt 字段 VARCHAR(32)，取 16 位随机串 */
	private static final int SALT_LENGTH = 16;

	@Override
	public User create(UserCreateRequest request) {
		// 用户名唯一性校验（表未建唯一索引，故在业务层兜底）
		LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
				.eq(User::getUsername, request.getUsername());
		if (exists(wrapper)) {
			throw new BusinessException(ResultCode.PARAM_ERROR, "用户名已存在");
		}

		// 生成盐值并用 SHA-256(明文密码 + 盐) 加密，密文 64 位，满足 password VARCHAR(100)
		String salt = IdUtil.simpleUUID().substring(0, SALT_LENGTH);
		String encrypted = SecureUtil.sha256(request.getPassword() + salt);

		User user = new User();
		user.setUsername(request.getUsername());
		user.setPassword(encrypted);
		user.setSalt(salt);
		user.setStatus(STATUS_ENABLED);
		user.setAvatarUrl(request.getAvatarUrl());
		user.setEmail(request.getEmail());
		user.setPhone(request.getPhone());
		save(user);
		return user;
	}

	@Override
	public User update(Integer id, UserUpdateRequest request) {
		// 先确认存在，避免 updateById 影响 0 行却返回成功
		getOrThrow(id);

		User user = new User();
		user.setId(id);
		user.setAvatarUrl(request.getAvatarUrl());
		user.setEmail(request.getEmail());
		user.setPhone(request.getPhone());
		user.setStatus(request.getStatus());
		updateById(user);
		return getById(id);
	}

	@Override
	public User getOrThrow(Integer id) {
		User user = getById(id);
		if (user == null) {
			throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
		}
		return user;
	}

	@Override
	public IPage<User> page(long current, long size, String username) {
		LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
				.like(StrUtil.isNotBlank(username), User::getUsername, username);
		return page(Page.of(current, size), wrapper);
	}
}

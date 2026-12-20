package com.cloudplatform.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cloudplatform.backend.dto.*;
import com.cloudplatform.backend.entity.UserEntity;
import com.cloudplatform.backend.vo.LoginUserVO;
import com.cloudplatform.backend.vo.UserVO;

/**
 * 用户服务接口。
 *
 * <p>继承 MyBatis-Plus 的 {@link IService} 后，分页、按 ID 查询、删除等通用能力
 * 可直接在控制层调用，这里只声明带业务逻辑的方法。
 */
public interface UserService extends IService<UserEntity> {

	/** 新增用户：校验用户名唯一、生成盐值并加密密码 */
	UserVO create(UserCreateRequest request);

	/** 更新用户：仅更新请求中非 null 的字段 */
	UserVO update(Integer id, UserUpdateRequest request);

	/** 按 ID 查询，不存在时抛业务异常 */
	UserVO getOrThrow(Integer id);

	/** 分页查询，支持按用户名模糊匹配 */
	IPage<UserVO> page(long current, long size, String username);

	Boolean updatePassword(PasswordRequest request);

	LoginUserVO login(LoginRequest request);

	/** 删除当前登录 Token */
	void logout(String token);

	void register(RegisterRequest request);

	/** 新增管理员账号：绑定 ADMIN 角色，拥有系统全部权限 */
	UserVO createAdmin(AdminCreateRequest request);
}

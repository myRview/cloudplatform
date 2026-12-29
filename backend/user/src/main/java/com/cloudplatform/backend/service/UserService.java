package com.cloudplatform.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cloudplatform.backend.dto.*;
import com.cloudplatform.backend.entity.UserEntity;
import com.cloudplatform.backend.vo.LoginUserVO;
import com.cloudplatform.backend.vo.ProfileVO;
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

	/** 分页查询，支持状态、角色、邮箱/手机号、注册时间范围等多条件筛选，响应默认脱敏并附带角色与最后登录信息 */
	IPage<UserVO> page(UserQueryRequest query);

	Boolean updatePassword(PasswordRequest request);

	LoginUserVO login(LoginRequest request);

	/** 删除当前登录 Token */
	void logout(String token);

	void register(RegisterRequest request);

	/** 新增管理员账号：绑定 ADMIN 角色，拥有系统全部权限 */
	UserVO createAdmin(AdminCreateRequest request);

	/** 获取当前登录用户的个人中心资料（含角色与权限） */
	ProfileVO getProfile();

	/** 更新当前登录用户的个人资料 */
	ProfileVO updateProfile(ProfileUpdateRequest request);

	/** 修改当前登录用户的密码（需校验当前密码） */
	void changePassword(PasswordChangeRequest request);
}

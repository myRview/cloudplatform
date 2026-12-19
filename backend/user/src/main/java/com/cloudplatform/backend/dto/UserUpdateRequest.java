package com.cloudplatform.backend.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 更新用户请求（部分更新）。
 *
 * <p>为 null 的字段不更新：MyBatis-Plus 默认 NOT_NULL 更新策略会自动忽略 null 列。
 * 用户名、密码、盐值不允许在此修改，避免越权改密；如需改密请单独提供接口。
 */
@Data
public class UserUpdateRequest {

	@Size(max = 255, message = "头像 URL 长度不能超过 255")
	private String avatarUrl;

	@Size(max = 100, message = "邮箱长度不能超过 100")
	private String email;

	@Size(max = 20, message = "手机号长度不能超过 20")
	private String phone;

	/** 状态：1-启用，0-禁用 */
	private Integer status;
}

package com.cloudplatform.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增用户请求。
 *
 * <p>表中除 id/时间/密码/盐值/状态外的字段均为 NOT NULL 且无默认值，故在此必填。
 * password 传明文，由服务层生成 salt 并加密后落库；status 固定为 1（启用）。
 */
@Data
public class UserCreateRequest {

	@NotBlank(message = "用户名不能为空")
	@Size(max = 50, message = "用户名长度不能超过 50")
	private String username;

	@NotBlank(message = "密码不能为空")
	@Size(max = 100, message = "密码长度不能超过 100")
	private String password;

//	@NotBlank(message = "头像 URL 不能为空")
//	@Size(max = 255, message = "头像 URL 长度不能超过 255")
	private String avatarUrl;

	@NotBlank(message = "邮箱不能为空")
	@Size(max = 100, message = "邮箱长度不能超过 100")
	private String email;

	@NotBlank(message = "手机号不能为空")
	@Size(max = 20, message = "手机号长度不能超过 20")
	private String phone;
}

package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户实体，对应表 c_user。
 *
 * <p>id / createTime / updateTime 由 {@link BaseEntity} 统一提供。
 * password 与 salt 标记 {@code @JsonIgnore}，避免接口响应中泄露敏感信息；
 * 写入密码走 UserCreateRequest，由服务层加密后赋值。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_user")
public class UserEntity extends BaseEntity {

	/** 用户名 */
	private String username;

	/** 密码（加密后） */
	@JsonIgnore
	private String password;

	/** 盐值（用于密码加密） */
	@JsonIgnore
	private String salt;

	/** 状态：1-启用，0-禁用 */
	private Integer status;

	/** 头像 URL，对应 avatar_url */
	private String avatarUrl;

	/** 邮箱 */
	private String email;

	/** 手机号 */
	private String phone;

	/** 最后登录时间 */
	private java.time.LocalDateTime lastLoginTime;

	/** 最后登录 IP */
	private String lastLoginIp;
}

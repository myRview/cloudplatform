package com.cloudplatform.backend.common;

import lombok.Getter;

/**
 * 接口状态码枚举，统一定义接口返回的业务状态码与描述。
 * 可与 {@link Result} 配合使用，作为响应 code/message 的常量来源。
 */
@Getter
public enum ResultCode {

	/** 请求成功 */
	SUCCESS(0, "请求成功"),

	/** 请求参数错误 */
	PARAM_ERROR(400, "请求参数错误"),
	/** 未登录或登录已过期 */
	UNAUTHORIZED(401, "未登录或登录已过期"),
	/** 没有访问权限 */
	FORBIDDEN(403, "没有访问权限"),
	/** 请求资源不存在 */
	NOT_FOUND(404, "请求资源不存在"),

	/** 需要图形验证码（登录连续失败达到阈值） */
	CAPTCHA_REQUIRED(428, "请输入图形验证码"),
	/** 登录尝试次数过多，临时锁定 */
	ACCOUNT_LOCKED(429, "登录尝试过于频繁，请稍后再试"),

	/** 系统内部错误 */
	INTERNAL_ERROR(500, "系统内部错误");

	private final int code;
	private final String description;

	ResultCode(int code, String description) {
		this.code = code;
		this.description = description;
	}

	/**
	 * 根据状态码查找枚举，未匹配返回 null。
	 */
	public static ResultCode getByCode(int code) {
		for (ResultCode value : values()) {
			if (value.code == code) {
				return value;
			}
		}
		return null;
	}
}

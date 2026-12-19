package com.cloudplatform.backend.exception;

import com.cloudplatform.backend.common.ResultCode;
import lombok.Getter;

/**
 * 全局自定义业务异常，携带错误码与错误信息。
 * 业务层可直接抛出，由 {@link GlobalExceptionHandler} 统一捕获并封装为 Result 返回。
 */
@Getter
public class BusinessException extends RuntimeException {

	/** 异常对应的状态码枚举 */
	private final ResultCode resultCode;

	/** 错误码（供 GlobalExceptionHandler 读取） */
	private final int code;

	/** 默认系统内部错误，消息自定义 */
	public BusinessException(String message) {
		this(ResultCode.INTERNAL_ERROR, message);
	}

	/** 使用枚举的状态码与描述 */
	public BusinessException(ResultCode resultCode) {
		this(resultCode, resultCode.getDescription());
	}

	/** 使用枚举状态码 + 自定义消息 */
	public BusinessException(ResultCode resultCode, String message) {
		super(message);
		this.resultCode = resultCode;
		this.code = resultCode.getCode();
	}

	/** 使用枚举状态码 + 自定义消息 + 原因 */
	public BusinessException(ResultCode resultCode, String message, Throwable cause) {
		super(message, cause);
		this.resultCode = resultCode;
		this.code = resultCode.getCode();
	}

	/** 兼容：直接传错误码 */
	public BusinessException(int code, String message) {
		super(message);
		this.code = code;
		this.resultCode = ResultCode.getByCode(code);
	}

	/** 兼容：直接传错误码 + 原因 */
	public BusinessException(int code, String message, Throwable cause) {
		super(message, cause);
		this.code = code;
		this.resultCode = ResultCode.getByCode(code);
	}
}

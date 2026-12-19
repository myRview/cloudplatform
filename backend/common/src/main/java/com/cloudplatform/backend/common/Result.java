package com.cloudplatform.backend.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 通用接口响应封装，供各业务模块复用。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Result<T> {

	private int code;
	private String message;
	private T data;

	public static <T> Result<T> ok(T data) {
		return new Result<>(0, "success", data);
	}

	public static <T> Result<T> fail(int code, String message) {
		return new Result<>(code, message, null);
	}
}

package com.cloudplatform.backend.exception;

import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.cloudplatform.backend.common.Result;

import lombok.extern.slf4j.Slf4j;

/**
 * 全局异常处理器，统一封装各业务模块的异常响应。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	/** 自定义业务异常 */
	@ExceptionHandler(BusinessException.class)
	public Result<Void> handleGlobalException(BusinessException e) {
		log.warn("业务异常: code={}, message={}", e.getCode(), e.getMessage());
		return Result.fail(e.getCode(), e.getMessage());
	}

	/** 参数校验异常 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Result<Void> handleValidationException(MethodArgumentNotValidException e) {
		String message = e.getBindingResult().getFieldErrors().stream()
				.map(FieldError::getDefaultMessage)
				.collect(Collectors.joining("; "));
		log.warn("参数校验失败: {}", message);
		return Result.fail(400, message);
	}

	/** 未知系统异常 */
	@ExceptionHandler(Exception.class)
	@ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
	public Result<Void> handleException(Exception e) {
		log.error("系统异常", e);
		return Result.fail(500, "系统内部错误");
	}
}

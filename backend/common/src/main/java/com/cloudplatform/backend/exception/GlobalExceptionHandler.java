package com.cloudplatform.backend.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.cloudplatform.backend.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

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

	/** Sa-Token 未登录 / Token 失效 */
	@ExceptionHandler(NotLoginException.class)
	public Result<Void> handleNotLogin(NotLoginException e) {
		log.warn("未登录: type={}, message={}", e.getType(), e.getMessage());
		return Result.fail(401, "请先登录");
	}

	/** Sa-Token 角色不足 */
	@ExceptionHandler(NotRoleException.class)
	public Result<Void> handleNotRole(NotRoleException e) {
		log.warn("角色不足: role={}", e.getRole());
		return Result.fail(403, "没有访问权限，需要角色：" + e.getRole());
	}

	/** Sa-Token 权限不足 */
	@ExceptionHandler(NotPermissionException.class)
	public Result<Void> handleNotPermission(NotPermissionException e) {
		log.warn("权限不足: permission={}", e.getPermission());
		return Result.fail(403, "没有访问权限，缺少权限：" + e.getPermission());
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

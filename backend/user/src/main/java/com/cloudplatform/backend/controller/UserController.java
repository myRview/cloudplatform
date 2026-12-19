package com.cloudplatform.backend.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.dto.UserCreateRequest;
import com.cloudplatform.backend.dto.UserUpdateRequest;
import com.cloudplatform.backend.entity.User;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.service.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 用户管理接口。
 */
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Tag(name = "用户管理", description = "用户的增删改查接口")
public class UserController {

	private final UserService userService;

	@PostMapping
	@Operation(summary = "新增用户", description = "密码传明文，服务端生成盐值并加密后落库；响应中不包含密码与盐值。")
	public Result<User> create(@Valid @RequestBody UserCreateRequest request) {
		return Result.ok(userService.create(request));
	}

	@PutMapping("/{id}")
	@Operation(summary = "更新用户", description = "仅更新请求中非 null 的字段，用户名与密码不可在此修改。")
	public Result<User> update(@PathVariable Integer id, @Valid @RequestBody UserUpdateRequest request) {
		return Result.ok(userService.update(id, request));
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "删除用户")
	public Result<Void> delete(@PathVariable Integer id) {
		if (!userService.removeById(id)) {
			throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在或已被删除");
		}
		return Result.ok(null);
	}

	@GetMapping("/{id}")
	@Operation(summary = "按 ID 查询用户")
	public Result<User> get(@PathVariable Integer id) {
		return Result.ok(userService.getOrThrow(id));
	}

	@GetMapping
	@Operation(summary = "分页查询用户", description = "支持按用户名模糊查询，默认第 1 页、每页 10 条。")
	public Result<IPage<User>> page(
			@RequestParam(defaultValue = "1") long current,
			@RequestParam(defaultValue = "10") long size,
			@RequestParam(required = false) String username) {
		return Result.ok(userService.page(current, size, username));
	}
}

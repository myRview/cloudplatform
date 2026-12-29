package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.dto.PasswordRequest;
import com.cloudplatform.backend.dto.UserCreateRequest;
import com.cloudplatform.backend.dto.UserQueryRequest;
import com.cloudplatform.backend.dto.UserUpdateRequest;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.service.UserService;
import com.cloudplatform.backend.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 用户管理接口。
 */
@RestController
@RequestMapping("/users")
@SaCheckRole(RoleCode.ADMIN_CODE)
@Tag(name = "用户管理", description = "用户的增删改查接口（仅管理员）")
public class UserController {

    @Autowired
    private UserService userService;

    @PostMapping
    @Operation(summary = "新增用户", description = "密码传明文，服务端生成盐值并加密后落库；响应中不包含密码与盐值。")
    public Result<UserVO> create(@Valid @RequestBody UserCreateRequest request) {
        return Result.ok(userService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新用户", description = "仅更新请求中非 null 的字段，用户名与密码不可在此修改。")
    public Result<UserVO> update(@PathVariable Integer id, @Valid @RequestBody UserUpdateRequest request) {
        return Result.ok(userService.update(id, request));
    }

    @PostMapping("/updatePassword")
    @Operation(summary = "修改密码", description = "修改密码")
    public Result<Boolean> updatePassword(@Valid @RequestBody PasswordRequest request) {
        return Result.ok(userService.updatePassword(request));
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
    public Result<UserVO> get(@PathVariable Integer id) {
        return Result.ok(userService.getOrThrow(id));
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询用户", description = "支持状态、角色、邮箱/手机号、注册时间范围筛选；邮箱与手机号默认脱敏，返回角色及最后登录时间/IP。")
    public Result<IPage<UserVO>> page(@ModelAttribute UserQueryRequest query) {
        return Result.ok(userService.page(query));
    }

    @GetMapping("/count")
    @Operation(summary = "查询用户总数")
    public Result<Long> count() {
        return Result.ok(userService.count());
    }
}

package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.dto.PasswordChangeRequest;
import com.cloudplatform.backend.dto.ProfileUpdateRequest;
import com.cloudplatform.backend.service.UserService;
import com.cloudplatform.backend.vo.ProfileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人中心接口：仅操作当前登录用户自己的资料与密码。
 */
@RestController
@RequestMapping("/profile")
@SaCheckLogin
@Tag(name = "个人中心", description = "当前登录用户资料与密码管理")
public class ProfileController {

    @Autowired
    private UserService userService;

    @GetMapping
    @Operation(summary = "查询个人资料", description = "返回基本信息、角色码与权限码")
    public Result<ProfileVO> getProfile() {
        return Result.ok(userService.getProfile());
    }

    @PutMapping
    @Operation(summary = "更新个人资料", description = "仅更新邮箱、手机号与头像URL")
    public Result<ProfileVO> updateProfile(@Valid @RequestBody ProfileUpdateRequest request) {
        return Result.ok(userService.updateProfile(request));
    }

    @PostMapping("/password")
    @Operation(summary = "修改个人密码", description = "需校验当前密码")
    public Result<Void> changePassword(@Valid @RequestBody PasswordChangeRequest request) {
        userService.changePassword(request);
        return Result.ok(null);
    }
}

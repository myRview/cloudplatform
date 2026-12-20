package com.cloudplatform.backend.controller;

import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.dto.AdminCreateRequest;
import com.cloudplatform.backend.dto.LoginRequest;
import com.cloudplatform.backend.dto.RegisterRequest;
import com.cloudplatform.backend.vo.UserVO;
import com.cloudplatform.backend.service.UserService;
import com.cloudplatform.backend.vo.LoginUserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "登录认证", description = "登录、登出与当前登录用户")
@RestController
@RequestMapping("/user")
public class LoginController {

    @Autowired
    private  UserService userService;

    @PostMapping("/login")
    @Operation(summary = "用户登录")
    public Result<LoginUserVO> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(userService.login(request));
    }

    @PostMapping("/register")
    @Operation(summary = "用户注册", description = "注册用户默认绑定普通用户角色")
    public Result<Void> register(@Valid @RequestBody RegisterRequest request) {
        userService.register(request);
        return Result.ok(null);
    }

    @PostMapping("/admin")
    @Operation(summary = "新增管理员账号", description = "创建账号并绑定管理员角色，拥有系统全部权限")
    public Result<UserVO> createAdmin(@Valid @RequestBody AdminCreateRequest request) {
        return Result.ok(userService.createAdmin(request));
    }

    @PostMapping("/logout")
    @Operation(summary = "用户登出")
    public Result<Void> logout() {
        userService.logout(LoginUserContext.getCurrentUser().getToken());
        return Result.ok(null);
    }

    @GetMapping("/current")
    @Operation(summary = "获取当前登录用户")
    public Result<LoginUserVO> current() {
        return Result.ok(LoginUserContext.getCurrentUser());
    }
}

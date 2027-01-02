package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.dto.AdminCreateRequest;
import com.cloudplatform.backend.dto.LoginRequest;
import com.cloudplatform.backend.dto.RegisterRequest;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.vo.UserVO;
import com.cloudplatform.backend.service.CaptchaService;
import com.cloudplatform.backend.service.UserService;
import com.cloudplatform.backend.vo.CaptchaVO;
import com.cloudplatform.backend.vo.LoginUserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "登录认证", description = "登录、登出与当前登录用户")
@RestController
public class LoginController {

    @Autowired
    private  UserService userService;

    @Autowired
    private CaptchaService captchaService;

    @GetMapping("/captcha")
    @Operation(summary = "获取登录图形验证码", description = "连续密码错误后登录需附带返回的 key 与识别结果")
    public Result<CaptchaVO> captcha() {
        return Result.ok(captchaService.generate());
    }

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
    @SaCheckRole(RoleCode.ADMIN_CODE)
    @Operation(summary = "新增管理员账号", description = "仅管理员可调用，创建账号并绑定管理员角色")
    public Result<UserVO> createAdmin(@Valid @RequestBody AdminCreateRequest request) {
        return Result.ok(userService.createAdmin(request));
    }

    @PostMapping("/logout")
    @SaCheckLogin
    @Operation(summary = "用户登出")
    public Result<Void> logout() {
        userService.logout(LoginUserContext.getCurrentUser().getToken());
        return Result.ok(null);
    }

    @GetMapping("/current")
    @SaCheckLogin
    @Operation(summary = "获取当前登录用户")
    public Result<LoginUserVO> current() {
        return Result.ok(LoginUserContext.getCurrentUser());
    }
}

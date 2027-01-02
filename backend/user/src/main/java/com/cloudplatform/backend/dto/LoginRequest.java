package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "登录请求")
@Data
public class LoginRequest {

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "邮箱")
    private String email;

    @Schema(description = "密码")
//    @NotBlank(message = "密码不能为空")
    private String password;

    @Schema(description = "登录类型")
    private String loginType;

    @Schema(description = "验证码")
    private String code;

    @Schema(description = "图形验证码标识（密码登录必填）")
    private String captchaKey;

    @Schema(description = "图形验证码答案（密码登录必填）")
    private String captchaCode;
}

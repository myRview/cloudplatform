package com.cloudplatform.backend.dto;

import com.cloudplatform.backend.constant.VerifyCodeConst;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Schema(description = "发送验证码请求")
@Data
public class SendVerifyCodeRequest {

    @Schema(description = "接收目标：手机号或邮箱")
    @NotBlank(message = "接收目标不能为空")
    private String target;

    @Schema(description = "类型")
    private VerifyCodeConst.CodeType type;

    @Schema(description = "图形验证码标识，发送前必须校验")
    @NotBlank(message = "请输入图形验证码")
    private String captchaKey;

    @Schema(description = "图形验证码答案，发送前必须校验")
    @NotBlank(message = "请输入图形验证码")
    private String captchaCode;
}

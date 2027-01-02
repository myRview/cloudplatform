package com.cloudplatform.backend.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录图形验证码响应。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "图形验证码")
public class CaptchaVO {

    @Schema(description = "验证码标识，登录时需原样回传")
    private String key;

    @Schema(description = "Base64 Data URL 图片，可直接赋给 img src")
    private String image;
}

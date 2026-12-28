package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class ProfileUpdateRequest {

    @Schema(description = "头像URL")
    private String avatarUrl;

    @Schema(description = "邮箱")
    private String email;

    @Schema(description = "手机号")
    private String phone;
}

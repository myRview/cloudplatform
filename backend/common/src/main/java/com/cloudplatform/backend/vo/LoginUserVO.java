package com.cloudplatform.backend.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "登录用户信息")
@Data
public class LoginUserVO {

    @Schema(description = "用户ID")
    private Integer id;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "登录token")
    private String token;

    @Schema(description = "角色标识列表")
    private List<String> roles;

}

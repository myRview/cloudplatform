package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class RoleCreateRequest {

    @Schema(description = "角色名称")
    @NotBlank(message = "角色名称不能为空")
    private String name;

    @Schema(description = "角色标识，如 ADMIN、USER")
    @NotBlank(message = "角色标识不能为空")
    private String code;

    @Schema(description = "角色描述")
    private String description;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;
}

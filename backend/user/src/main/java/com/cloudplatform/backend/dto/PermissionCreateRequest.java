package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PermissionCreateRequest {

    @Schema(description = "权限名称")
    @NotBlank(message = "权限名称不能为空")
    private String name;

    @Schema(description = "权限标识，如 system:user:list")
    @NotBlank(message = "权限标识不能为空")
    private String code;

    @Schema(description = "权限类型：1-菜单，2-按钮，3-接口")
    private Integer type;

    @Schema(description = "父级 ID，0 表示顶级")
    private Integer parentId;

    @Schema(description = "资源路径 / 前端路由")
    private String path;

    @Schema(description = "权限描述")
    private String description;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;
}

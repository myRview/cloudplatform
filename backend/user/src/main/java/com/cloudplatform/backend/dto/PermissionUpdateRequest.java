package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class PermissionUpdateRequest {

    @Schema(description = "权限名称")
    private String name;

    @Schema(description = "权限标识，如 system:user:list")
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

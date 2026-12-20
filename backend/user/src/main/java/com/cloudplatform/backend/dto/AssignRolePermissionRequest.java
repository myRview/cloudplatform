package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class AssignRolePermissionRequest {

    @Schema(description = "角色 ID")
    @NotNull(message = "角色 ID 不能为空")
    private Integer roleId;

    @Schema(description = "权限 ID 列表（空列表表示清空角色权限）")
    @NotNull(message = "权限列表不能为空")
    private List<Integer> permissionIds;
}

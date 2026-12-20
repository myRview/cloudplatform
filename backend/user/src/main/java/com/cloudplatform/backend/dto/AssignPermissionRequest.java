package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class AssignPermissionRequest {

    @Schema(description = "用户 ID")
    @NotNull(message = "用户 ID 不能为空")
    private Integer userId;

    @Schema(description = "权限 ID 列表（空列表表示清空该用户权限）")
    @NotNull(message = "权限列表不能为空")
    private List<Integer> permissionIds;
}

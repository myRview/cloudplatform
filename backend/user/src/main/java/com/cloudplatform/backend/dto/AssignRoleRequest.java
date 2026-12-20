package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class AssignRoleRequest {

    @Schema(description = "用户 ID")
    @NotNull(message = "用户 ID 不能为空")
    private Integer userId;

    @Schema(description = "角色 ID 列表（空列表表示清空用户角色）")
    @NotNull(message = "角色列表不能为空")
    private List<Integer> roleIds;
}

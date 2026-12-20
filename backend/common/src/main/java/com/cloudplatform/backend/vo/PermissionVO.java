package com.cloudplatform.backend.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PermissionVO implements Serializable {

    @Schema(description = "主键")
    private Integer id;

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

    @Schema(description = "创建时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public static PermissionVO of(Integer id, String name, String code, Integer type,
                                  Integer parentId, String path, String description,
                                  Integer status, LocalDateTime createTime) {
        return new PermissionVO(id, name, code, type, parentId, path, description, status, createTime);
    }
}

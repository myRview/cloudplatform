package com.cloudplatform.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 用户列表多条件筛选参数（GET 查询参数绑定）。
 */
@Data
public class UserQueryRequest {

    @Schema(description = "当前页，默认 1")
    private long current = 1;

    @Schema(description = "每页条数，默认 10")
    private long size = 10;

    @Schema(description = "用户名模糊匹配")
    private String username;

    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;

    @Schema(description = "角色 ID")
    private Integer roleId;

    @Schema(description = "角色标识，如 ADMIN、USER")
    private String roleCode;

    @Schema(description = "邮箱模糊匹配")
    private String email;

    @Schema(description = "手机号模糊匹配")
    private String phone;

    @Schema(description = "注册开始时间，支持 yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss")
    private String createTimeStart;

    @Schema(description = "注册结束时间，支持 yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss")
    private String createTimeEnd;
}

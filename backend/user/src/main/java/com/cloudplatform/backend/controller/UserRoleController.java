package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.dto.AssignRoleRequest;
import com.cloudplatform.backend.service.RoleService;
import com.cloudplatform.backend.service.UserRoleService;
import com.cloudplatform.backend.vo.RoleVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户角色分配接口。
 */
@RestController
@RequestMapping("/user-roles")
@SaCheckRole(RoleCode.ADMIN_CODE)
@Tag(name = "用户角色", description = "用户角色的分配与查询（仅管理员）")
public class UserRoleController {

    @Autowired
    private UserRoleService userRoleService;

    @Autowired
    private RoleService roleService;

    @PostMapping("/assign")
    @Operation(summary = "分配角色", description = "全量替换用户角色，传空列表表示清空")
    public Result<Void> assign(@Valid @RequestBody AssignRoleRequest request) {
        userRoleService.assign(request.getUserId(), request.getRoleIds());
        return Result.ok(null);
    }

    @DeleteMapping("/{userId}")
    @Operation(summary = "清空用户全部角色")
    public Result<Void> clear(@PathVariable Integer userId) {
        userRoleService.clear(userId);
        return Result.ok(null);
    }

    @GetMapping("/{userId}")
    @Operation(summary = "查询用户拥有的角色")
    public Result<List<RoleVO>> listByUser(@PathVariable Integer userId) {
        return Result.ok(roleService.listRolesByUserId(userId));
    }
}

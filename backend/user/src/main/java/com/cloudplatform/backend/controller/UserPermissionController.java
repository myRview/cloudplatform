package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.dto.AssignPermissionRequest;
import com.cloudplatform.backend.service.UserPermissionService;
import com.cloudplatform.backend.vo.PermissionVO;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户权限分配接口。
 */
@RestController
@RequestMapping("/user-permissions")
@SaCheckRole(RoleCode.ADMIN_CODE)
@Tag(name = "用户权限", description = "用户权限的分配与查询（仅管理员）")
public class UserPermissionController {

    @Autowired
    private UserPermissionService userPermissionService;

    @PostMapping("/assign")
    @Operation(summary = "分配权限", description = "全量替换用户权限，传空列表表示清空")
    public Result<Void> assign(@Valid @RequestBody AssignPermissionRequest request) {
        userPermissionService.assign(request.getUserId(), request.getPermissionIds());
        return Result.ok(null);
    }

    @PostMapping("/revoke")
    @Operation(summary = "撤销单个权限")
    public Result<Void> revoke(@RequestParam Integer userId, @RequestParam Integer permissionId) {
        userPermissionService.revoke(userId, permissionId);
        return Result.ok(null);
    }

    @DeleteMapping("/{userId}")
    @Operation(summary = "清空用户全部权限")
    public Result<Void> clear(@PathVariable Integer userId) {
        userPermissionService.clear(userId);
        return Result.ok(null);
    }

    @GetMapping("/{userId}")
    @Operation(summary = "查询用户拥有的权限")
    public Result<List<PermissionVO>> listByUser(@PathVariable Integer userId) {
        return Result.ok(userPermissionService.listPermissionsByUserId(userId));
    }

    @GetMapping("/check")
    @Operation(summary = "判断当前登录用户是否拥有指定权限")
    public Result<Boolean> check(@RequestParam String code) {
        return Result.ok(userPermissionService.hasPermission(code));
    }
}

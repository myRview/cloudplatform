package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.dto.AssignRolePermissionRequest;
import com.cloudplatform.backend.dto.RoleCreateRequest;
import com.cloudplatform.backend.dto.RoleUpdateRequest;
import com.cloudplatform.backend.service.RoleService;
import com.cloudplatform.backend.vo.PermissionVO;
import com.cloudplatform.backend.vo.RoleVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 角色管理接口。
 */
@RestController
@RequestMapping("/roles")
@SaCheckRole(RoleCode.ADMIN_CODE)
@Tag(name = "角色管理", description = "角色的增删改查与权限配置（仅管理员）")
public class RoleController {

    @Autowired
    private RoleService roleService;

    @PostMapping
    @Operation(summary = "新增角色")
    public Result<RoleVO> create(@Valid @RequestBody RoleCreateRequest request) {
        return Result.ok(roleService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新角色")
    public Result<RoleVO> update(@PathVariable Integer id, @Valid @RequestBody RoleUpdateRequest request) {
        return Result.ok(roleService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除角色", description = "系统内置角色不可删除，删除时级联清理关联")
    public Result<Void> delete(@PathVariable Integer id) {
        roleService.delete(id);
        return Result.ok(null);
    }

    @GetMapping("/{id}")
    @Operation(summary = "按 ID 查询角色")
    public Result<RoleVO> get(@PathVariable Integer id) {
        return Result.ok(roleService.getOrThrow(id));
    }

    @GetMapping
    @Operation(summary = "分页查询角色")
    public Result<IPage<RoleVO>> page(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword) {
        return Result.ok(roleService.page(current, size, keyword));
    }

    @GetMapping("/all")
    @Operation(summary = "查询全部角色")
    public Result<List<RoleVO>> all() {
        return Result.ok(roleService.listAll());
    }

    @GetMapping("/{id}/permissions")
    @Operation(summary = "查询角色已配置的权限")
    public Result<List<PermissionVO>> permissions(@PathVariable Integer id) {
        return Result.ok(roleService.listPermissionsByRoleId(id));
    }

    @PostMapping("/permissions")
    @Operation(summary = "配置角色权限", description = "全量替换角色权限，传空列表表示清空")
    public Result<Void> assignPermissions(@Valid @RequestBody AssignRolePermissionRequest request) {
        roleService.assignPermissions(request.getRoleId(), request.getPermissionIds());
        return Result.ok(null);
    }
}

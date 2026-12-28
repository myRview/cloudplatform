package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.dto.PermissionCreateRequest;
import com.cloudplatform.backend.dto.PermissionUpdateRequest;
import com.cloudplatform.backend.service.PermissionService;
import com.cloudplatform.backend.vo.PermissionVO;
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
 * 权限管理接口。
 */
@RestController
@RequestMapping("/permissions")
@SaCheckRole(RoleCode.ADMIN_CODE)
@Tag(name = "权限管理", description = "权限的增删改查接口（仅管理员）")
public class PermissionController {

    @Autowired
    private PermissionService permissionService;

    @PostMapping
    @Operation(summary = "新增权限")
    public Result<PermissionVO> create(@Valid @RequestBody PermissionCreateRequest request) {
        return Result.ok(permissionService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新权限", description = "仅更新请求中非 null 的字段")
    public Result<PermissionVO> update(@PathVariable Integer id, @Valid @RequestBody PermissionUpdateRequest request) {
        return Result.ok(permissionService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除权限", description = "同时移除该权限与用户的所有关联")
    public Result<Void> delete(@PathVariable Integer id) {
        permissionService.delete(id);
        return Result.ok(null);
    }

    @GetMapping("/{id}")
    @Operation(summary = "按 ID 查询权限")
    public Result<PermissionVO> get(@PathVariable Integer id) {
        return Result.ok(permissionService.getOrThrow(id));
    }

    @GetMapping
    @Operation(summary = "分页查询权限", description = "支持按名称/标识模糊查询与类型筛选")
    public Result<IPage<PermissionVO>> page(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer type) {
        return Result.ok(permissionService.page(current, size, keyword, type));
    }

    @GetMapping("/all")
    @Operation(summary = "查询全部权限", description = "用于下拉选择，不分页")
    public Result<List<PermissionVO>> all() {
        return Result.ok(permissionService.listAll());
    }
}

package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.enums.PermissionCode;
import com.cloudplatform.backend.service.SensitiveDataService;
import com.cloudplatform.backend.vo.SensitiveAccessLogVO;
import com.cloudplatform.backend.vo.SensitivePlainVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 敏感信息明文查看与留痕接口；需具备 {@code system:user:sensitive:view} 权限。
 */
@RestController
@RequestMapping("/sensitive")
@Tag(name = "敏感信息审计", description = "查看明文（需权限并留痕）与审计记录查询")
public class SensitiveDataController {

    @Autowired
    private SensitiveDataService sensitiveDataService;

    @GetMapping("/users/{id}/plain")
    @SaCheckPermission(PermissionCode.USER_SENSITIVE_VIEW)
    @Operation(summary = "查看用户敏感信息明文", description = "需 system:user:sensitive:view 权限，每次调用自动写入留痕表")
    public Result<SensitivePlainVO> getPlain(@PathVariable Integer id) {
        return Result.ok(sensitiveDataService.getPlain(id));
    }

    @GetMapping("/pages")
    @SaCheckPermission(PermissionCode.USER_SENSITIVE_VIEW)
    @Operation(summary = "分页查询明文访问留痕", description = "可按目标用户 ID 或操作人 ID 过滤，按时间倒序")
    public Result<IPage<SensitiveAccessLogVO>> accessLogs(
            @RequestParam(required = false) Integer targetUserId,
            @RequestParam(required = false) Integer operatorId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(sensitiveDataService.pageAccessLogs(targetUserId, operatorId, current, size));
    }
}

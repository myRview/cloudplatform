package com.cloudplatform.backend.enums;

/**
 * 细粒度权限码常量，与 c_permission.code 保持一致。
 */
public final class PermissionCode {

    /** 查看用户手机号 / 邮箱明文（每次查看均写入 c_sensitive_access_log） */
    public static final String USER_SENSITIVE_VIEW = "system:user:sensitive:view";

    private PermissionCode() {
    }
}

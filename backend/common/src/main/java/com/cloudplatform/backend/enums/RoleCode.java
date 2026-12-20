package com.cloudplatform.backend.enums;

import lombok.Getter;

/**
 * 系统内置角色标识。
 */
@Getter
public enum RoleCode {

    /** 管理员：拥有系统全部权限 */
    ADMIN("ADMIN", "管理员"),
    /** 普通用户：仅拥有配置的权限 */
    USER("USER", "普通用户"),
    ;

    private final String code;
    private final String description;

    RoleCode(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static boolean isAdmin(String code) {
        return ADMIN.code.equals(code);
    }
}

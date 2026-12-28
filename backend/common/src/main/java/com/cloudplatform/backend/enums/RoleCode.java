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

    /** 注解等需编译期常量处使用 */
    public static final String ADMIN_CODE = "ADMIN";
    public static final String USER_CODE = "USER";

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

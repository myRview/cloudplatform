package com.cloudplatform.backend.enums;

import lombok.Getter;

@Getter
public enum PermissionType {

    menu(1, "菜单"),
    button(2, "按钮"),
    api(3, "接口"),
    ;

    private final int code;
    private final String description;

    PermissionType(int code, String description) {
        this.code = code;
        this.description = description;
    }

    /** 根据 code 查找枚举，未匹配返回 null */
    public static PermissionType getByCode(int code) {
        for (PermissionType value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return null;
    }
}

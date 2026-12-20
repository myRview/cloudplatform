package com.cloudplatform.backend.enums;

import lombok.Getter;

@Getter
public enum UserStatus {

    enabled(1, "启用"),
    disabled(0, "禁用"),
    ;

    private int code;
    private String description;

    UserStatus(int code, String description) {
        this.code = code;
        this.description = description;
    }

}

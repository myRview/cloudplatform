package com.cloudplatform.backend.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "个人中心用户信息")
@Data
public class ProfileVO {

    private Integer id;
    private String username;
    private Integer status;
    private String avatarUrl;
    private String email;
    private String phone;
    private LocalDateTime createTime;
    private List<String> roles;
    private List<String> permissions;
}

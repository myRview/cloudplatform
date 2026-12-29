package com.cloudplatform.backend.vo;

import com.cloudplatform.backend.utils.MaskUtil;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserVO implements Serializable {

    @Schema(description = "主键")
    private Integer id;

    /** 用户名 */
    @Schema(description = "用户名")
    private String username;

    /** 状态：1-启用，0-禁用 */
    @Schema(description = "状态：1-启用，0-禁用")
    private Integer status;

    /** 头像 URL，对应 avatar_url */
    @Schema(description = "头像 URL，对应 avatar_url")
    private String avatarUrl;

    /** 邮箱（默认脱敏，如 a***@x.com） */
    @Schema(description = "邮箱（默认脱敏）")
    private String email;

    /** 手机号（默认脱敏，如 138****5678） */
    @Schema(description = "手机号（默认脱敏）")
    private String phone;

    /** 创建时间 */
    @Schema(description = "创建时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /** 用户角色列表 */
    @Schema(description = "用户角色列表")
    private List<RoleVO> roles;

    /** 最后登录时间 */
    @Schema(description = "最后登录时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime lastLoginTime;

    /** 最后登录 IP */
    @Schema(description = "最后登录 IP")
    private String lastLoginIp;

    /** 当前登录人是否具备查看明文权限 */
    @Schema(description = "当前登录人是否具备查看明文权限")
    private Boolean canViewPlain;

    /** 兼容旧调用：构造时默认对邮箱与手机号脱敏 */
    public static UserVO of(Integer id, String username,
                            Integer status, String avatarUrl,
                            String email, String phone, LocalDateTime createTime) {
        return new UserVO(id, username, status, avatarUrl,
                MaskUtil.maskEmail(email), MaskUtil.maskPhone(phone), createTime,
                Collections.emptyList(), null, null, null);
    }

    /** 完整构造：列表场景使用，统一脱敏并附带角色与最后登录信息 */
    public static UserVO from(Integer id, String username, Integer status, String avatarUrl,
                              String email, String phone, LocalDateTime createTime,
                              List<RoleVO> roles, LocalDateTime lastLoginTime,
                              String lastLoginIp, Boolean canViewPlain) {
        return new UserVO(id, username, status, avatarUrl,
                MaskUtil.maskEmail(email), MaskUtil.maskPhone(phone), createTime,
                roles == null ? Collections.emptyList() : roles,
                lastLoginTime, lastLoginIp, canViewPlain);
    }
}

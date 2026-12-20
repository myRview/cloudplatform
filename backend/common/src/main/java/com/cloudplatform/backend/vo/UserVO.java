package com.cloudplatform.backend.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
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

    /** 邮箱 */
    @Schema(description = "邮箱")
    private String email;

    /** 手机号 */
    @Schema(description = "手机号")
    private String phone;

    /** 创建时间 */
    @Schema(description = "创建时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public static UserVO of(Integer id, String username,
                            Integer status, String avatarUrl,
                            String email, String phone, LocalDateTime createTime)
    {
        return new UserVO(id, username, status, avatarUrl, email, phone, createTime);
    }
}


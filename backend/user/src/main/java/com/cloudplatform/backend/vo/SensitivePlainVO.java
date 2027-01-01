package com.cloudplatform.backend.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 明文查看结果：包含目标用户的手机号与邮箱明文，同时返回本次留痕编号。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SensitivePlainVO {

    @Schema(description = "目标用户 ID")
    private Integer userId;

    @Schema(description = "目标用户名")
    private String username;

    @Schema(description = "手机号明文")
    private String phone;

    @Schema(description = "邮箱明文")
    private String email;

    @Schema(description = "本次查看留痕编号（MQ 异步落库，对应留痕表 message_id）")
    private String auditId;

    @Schema(description = "查看人 ID")
    private Integer viewedBy;

    @Schema(description = "查看时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime viewedAt;
}

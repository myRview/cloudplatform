package com.cloudplatform.backend.vo;

import com.cloudplatform.backend.entity.SensitiveAccessLogEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 敏感信息明文访问留痕记录。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SensitiveAccessLogVO {

    @Schema(description = "留痕 ID")
    private Integer id;

    @Schema(description = "留痕编号（MQ 消息 ID，与查看明文时返回的 auditId 一致）")
    private String messageId;

    @Schema(description = "操作人 ID")
    private Integer operatorId;

    @Schema(description = "操作人用户名")
    private String operatorUsername;

    @Schema(description = "被查看用户 ID")
    private Integer targetUserId;

    @Schema(description = "被查看用户名")
    private String targetUsername;

    @Schema(description = "查看字段")
    private String fields;

    @Schema(description = "操作人 IP")
    private String clientIp;

    @Schema(description = "User-Agent")
    private String userAgent;

    @Schema(description = "查看时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public static SensitiveAccessLogVO of(SensitiveAccessLogEntity entity) {
        return new SensitiveAccessLogVO(entity.getId(), entity.getMessageId(), entity.getOperatorId(),
                entity.getOperatorUsername(), entity.getTargetUserId(), entity.getTargetUsername(),
                entity.getFields(), entity.getClientIp(), entity.getUserAgent(), entity.getCreateTime());
    }
}

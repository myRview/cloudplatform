package com.cloudplatform.backend.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 敏感信息明文查看留痕消息体（JSON 序列化投递至 {@code operation.log.sensitive.queue}）。
 *
 * <p>消息中只包含操作人、目标用户、字段名与访问来源，绝不包含任何明文敏感值。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SensitiveAccessLogMessage {

    /**
     * 消息 ID（唯一，作为留痕编号与消费端幂等键）
     */
    private String messageId;

    /**
     * 操作人 ID
     */
    private Integer operatorId;

    /**
     * 操作人用户名
     */
    private String operatorUsername;

    /**
     * 被查看用户 ID
     */
    private Integer targetUserId;

    /**
     * 被查看用户名
     */
    private String targetUsername;

    /**
     * 查看的敏感字段，如 phone,email
     */
    private String fields;

    /**
     * 操作人 IP
     */
    private String clientIp;

    /**
     * User-Agent
     */
    private String userAgent;

    /**
     * 查看发生时间（毫秒时间戳），消费端用于回填 create_time
     */
    private Long accessTime;
}

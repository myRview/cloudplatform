package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 敏感信息明文访问留痕，对应表 c_sensitive_access_log。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_sensitive_access_log")
public class SensitiveAccessLogEntity extends BaseEntity {

    /** 消息 ID（MQ 异步留痕编号，同时作为幂等键，唯一索引） */
    private String messageId;

    /** 操作人 ID */
    private Integer operatorId;

    /** 操作人用户名 */
    private String operatorUsername;

    /** 被查看用户 ID */
    private Integer targetUserId;

    /** 被查看用户名 */
    private String targetUsername;

    /** 查看的敏感字段，如 phone,email */
    private String fields;

    /** 操作人 IP */
    private String clientIp;

    /** User-Agent */
    private String userAgent;
}

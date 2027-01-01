package com.cloudplatform.backend.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录日志消息体（JSON 序列化投递至 {@code operation.log.login.queue}）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginLogMessage {

    /**
     * 消息 ID（唯一，消费端幂等键）
     */
    private String messageId;

    /**
     * 用户 ID（登录失败且未匹配到用户时可为空）
     */
    private Integer userId;

    /**
     * 登录用户名
     */
    private String username;

    /**
     * 登录标识（脱敏后的用户名/邮箱/手机号）
     */
    private String loginIdentify;

    /**
     * 客户端 IP
     */
    private String clientIp;

    /**
     * User-Agent
     */
    private String userAgent;

    /**
     * 登录结果：1-成功，0-失败
     */
    private Integer status;

    /**
     * 失败原因
     */
    private String failureReason;

    /**
     * 登录发生时间（毫秒时间戳），消费端用于回填 create_time
     */
    private Long loginTime;
}

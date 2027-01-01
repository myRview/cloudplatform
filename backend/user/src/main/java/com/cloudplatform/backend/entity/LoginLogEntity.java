package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户登录日志，对应表 c_login_log。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_login_log")
public class LoginLogEntity extends BaseEntity {

    /** 消息 ID（MQ 异步日志幂等键，唯一索引） */
    private String messageId;

    /** 用户 ID（失败且未匹配到用户时可为空） */
    private Integer userId;

    /** 登录用户名 */
    private String username;

    /** 登录标识（脱敏后的用户名/邮箱/手机号） */
    private String loginIdentify;

    /** 客户端 IP */
    private String clientIp;

    /** User-Agent */
    private String userAgent;

    /** 登录结果：1-成功，0-失败 */
    private Integer status;

    /** 失败原因 */
    private String failureReason;
}

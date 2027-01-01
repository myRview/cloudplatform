package com.cloudplatform.backend.constant;

/**
 * 操作日志（登录日志、敏感信息访问留痕）MQ 相关常量。
 */
public final class OperationLogConst {

    /**
     * 操作日志交换机
     */
    public static final String EXCHANGE = "operation.log.exchange";

    /**
     * 登录日志队列
     */
    public static final String LOGIN_LOG_QUEUE = "operation.log.login.queue";

    /**
     * 登录日志路由键
     */
    public static final String LOGIN_LOG_ROUTING_KEY = "operation.log.login";

    /**
     * 敏感信息访问留痕队列
     */
    public static final String SENSITIVE_LOG_QUEUE = "operation.log.sensitive.queue";

    /**
     * 敏感信息访问留痕路由键
     */
    public static final String SENSITIVE_LOG_ROUTING_KEY = "operation.log.sensitive";

    private OperationLogConst() {
    }
}

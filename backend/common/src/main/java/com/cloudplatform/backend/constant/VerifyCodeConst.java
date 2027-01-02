package com.cloudplatform.backend.constant;

/**
 * 验证码相关常量（Redis 键、MQ 路由与有效期）。
 */
public final class VerifyCodeConst {

    /**
     * 验证码 Redis 键前缀：verify:code:{type}:{target}
     */
    public static final String CODE_KEY_PREFIX = "verify:code:";

    /**
     * 发送频率限制键前缀：verify:code:limit:{type}:{target}
     */
    public static final String LIMIT_KEY_PREFIX = "verify:code:limit:";

    /**
     * 验证码校验失败次数键前缀：verify:code:fail:{type}:{target}
     */
    public static final String FAIL_KEY_PREFIX = "verify:code:fail:";

    /**
     * 同一 IP 对同一目标的发送次数键前缀：send:ip:limit:{clientIp}:{target}
     */
    public static final String IP_LIMIT_KEY_PREFIX = "send:ip:limit:";

    /**
     * 同一 IP 当日总发送次数键前缀：send:ip:day:{clientIp}
     */
    public static final String IP_DAY_LIMIT_KEY_PREFIX = "send:ip:day:";

    /**
     * 同一 IP 对同一目标单日最多发送次数
     */
    public static final long IP_TARGET_DAILY_MAX_SENDS = 5L;

    /**
     * 同一 IP 单日最多发送次数（轮换目标轰炸兜底）
     */
    public static final long IP_DAILY_MAX_SENDS = 10L;

    /**
     * IP 维度限流窗口（秒）：24 小时
     */
    public static final long IP_LIMIT_WINDOW_SECONDS = 86400L;

    /**
     * 单个验证码允许的最大校验失败次数，超过后验证码失效需重新获取
     */
    public static final int MAX_VERIFY_ATTEMPTS = 5;

    /**
     * 验证码有效期（秒）
     */
    public static final long CODE_TTL_SECONDS = 300L;

    /**
     * 同一目标同一场景的发送间隔（秒）
     */
    public static final long SEND_INTERVAL_SECONDS = 60L;

    /**
     * 验证码位数
     */
    public static final int CODE_LENGTH = 6;

    /**
     * 验证码发送交换机
     */
    public static final String EXCHANGE = "verify.code.exchange";

    /**
     * 验证码发送队列
     */
    public static final String QUEUE = "verify.code.queue";

    /**
     * 验证码发送路由键
     */
    public static final String ROUTING_KEY = "verify.code.send";


    public enum CodeType {
        //手机号
        PHONE,
        //邮箱
        EMAIL
    }

    private VerifyCodeConst() {
    }
}

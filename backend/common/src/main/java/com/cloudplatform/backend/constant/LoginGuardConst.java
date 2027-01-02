package com.cloudplatform.backend.constant;

/**
 * 登录防爆破相关常量（Redis 键、失败阈值与锁定时长）。
 *
 * <p>身份维度按登录标识（用户名/邮箱/手机号规范化后）计数，IP 维度作为轮换账号爆破的兜底；
 * 两套计数独立，任一维度触发锁定即拒绝登录。
 */
public final class LoginGuardConst {

    /** 身份维度失败计数键前缀：login:fail:{identity} */
    public static final String FAIL_KEY_PREFIX = "login:fail:";

    /** 身份维度锁定键前缀：login:lock:{identity} */
    public static final String LOCK_KEY_PREFIX = "login:lock:";

    /** IP 维度失败计数键前缀：login:ip:fail:{clientIp} */
    public static final String IP_FAIL_KEY_PREFIX = "login:ip:fail:";

    /** IP 维度锁定键前缀：login:ip:lock:{clientIp} */
    public static final String IP_LOCK_KEY_PREFIX = "login:ip:lock:";

    /** 图形验证码键前缀：login:captcha:{key} */
    public static final String CAPTCHA_KEY_PREFIX = "login:captcha:";

    /** 身份维度连续失败达到该次数后强制要求图形验证码 */
    public static final int CAPTCHA_REQUIRED_AFTER_FAILS = 3;

    /** 身份维度连续失败达到该次数后锁定账号 */
    public static final int MAX_FAIL_ATTEMPTS = 5;

    /** IP 维度累计失败达到该次数后锁定该 IP（防止轮换账号爆破） */
    public static final int MAX_IP_FAIL_ATTEMPTS = 30;

    /** 失败计数与锁定的滑动窗口（秒）：15 分钟 */
    public static final long LOCK_WINDOW_SECONDS = 900L;

    /** 图形验证码有效期（秒）：5 分钟 */
    public static final long CAPTCHA_TTL_SECONDS = 300L;

    /** 图形验证码图片宽度（像素） */
    public static final int CAPTCHA_WIDTH = 132;

    /** 图形验证码图片高度（像素） */
    public static final int CAPTCHA_HEIGHT = 44;

    /** 图形验证码字符数 */
    public static final int CAPTCHA_CODE_LENGTH = 4;

    private LoginGuardConst() {
    }
}

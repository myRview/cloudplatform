package com.cloudplatform.backend.service;

import com.cloudplatform.backend.vo.CaptchaVO;

/**
 * 登录图形验证码服务。
 */
public interface CaptchaService {

    /**
     * 生成一次性图形验证码，答案写入 Redis 并设置有效期。
     */
    CaptchaVO generate();

    /**
     * 校验并消费图形验证码（先删除再比对，保证一次性使用、防重放）。
     *
     * @throws com.cloudplatform.backend.exception.BusinessException 答案缺失、过期或错误时抛出
     */
    void verifyAndConsume(String key, String code);
}

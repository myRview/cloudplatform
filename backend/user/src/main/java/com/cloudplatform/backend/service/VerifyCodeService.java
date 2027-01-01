package com.cloudplatform.backend.service;

import com.cloudplatform.backend.dto.SendVerifyCodeRequest;

/**
 * 验证码服务。
 */
public interface VerifyCodeService {

    /**
     * 发送验证码：校验目标与场景、限制发送频率，并将发送任务投递到 MQ。
     * 验证码的生成与 Redis 存储由消费端完成。
     */
    void sendCode(SendVerifyCodeRequest request);
}

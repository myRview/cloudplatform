package com.cloudplatform.backend.service.impl;

import cn.hutool.captcha.CaptchaUtil;
import cn.hutool.captcha.ShearCaptcha;
import cn.hutool.captcha.generator.RandomGenerator;
import cn.hutool.core.util.StrUtil;
import com.cloudplatform.backend.cache.RedisCache;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.constant.LoginGuardConst;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.service.CaptchaService;
import com.cloudplatform.backend.utils.RequestInfoUtil;
import com.cloudplatform.backend.vo.CaptchaVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * 基于 Hutool 的登录图形验证码实现：答案仅存 Redis，不回传前端；一次性消费防重放。
 */
@Service
public class CaptchaServiceImpl implements CaptchaService {

    /** 排除易混淆字符 0/O/1/I/L */
    private static final String CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    @Autowired
    private RedisCache redisCache;

    @Override
    public CaptchaVO generate() {
        // 防止图形验证码接口被高频刷取导致图片生成与 Redis 写入被滥用
        String clientIp = RequestInfoUtil.getClientIp();
        String limitKey = LoginGuardConst.CAPTCHA_KEY_PREFIX + "limit:"
                + (StrUtil.isBlank(clientIp) ? "unknown" : clientIp);
        if (!Boolean.TRUE.equals(redisCache.setIfAbsent(limitKey, "1", Duration.ofSeconds(1)))) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "图形验证码获取过于频繁，请稍后再试");
        }

        ShearCaptcha captcha = CaptchaUtil.createShearCaptcha(
                LoginGuardConst.CAPTCHA_WIDTH,
                LoginGuardConst.CAPTCHA_HEIGHT,
                LoginGuardConst.CAPTCHA_CODE_LENGTH,
                6);
        captcha.setGenerator(new RandomGenerator(CODE_CHARS, LoginGuardConst.CAPTCHA_CODE_LENGTH));
        captcha.createCode();

        String key = UUID.randomUUID().toString().replace("-", "");
        redisCache.set(captchaKey(key), captcha.getCode(),
                Duration.ofSeconds(LoginGuardConst.CAPTCHA_TTL_SECONDS));
        return new CaptchaVO(key, captcha.getImageBase64Data());
    }

    @Override
    public void verifyAndConsume(String key, String code) {
        if (StrUtil.isBlank(key) || StrUtil.isBlank(code)) {
            throw new BusinessException(ResultCode.CAPTCHA_REQUIRED, "请输入图形验证码");
        }
        String redisKey = captchaKey(key);
        String expected = redisCache.get(redisKey);
        if (StrUtil.isBlank(expected)) {
            throw new BusinessException(ResultCode.CAPTCHA_REQUIRED, "图形验证码已过期，请点击图片刷新");
        }
        // 先删后比：无论答案对错都作废当前验证码，杜绝暴力重试同一张图
        Boolean removed = redisCache.delete(redisKey);
        if (!Boolean.TRUE.equals(removed)) {
            throw new BusinessException(ResultCode.CAPTCHA_REQUIRED, "图形验证码已失效，请点击图片刷新");
        }
        if (!expected.equalsIgnoreCase(StrUtil.trim(code))) {
            throw new BusinessException(ResultCode.CAPTCHA_REQUIRED, "图形验证码错误");
        }
    }

    private static String captchaKey(String key) {
        return LoginGuardConst.CAPTCHA_KEY_PREFIX + key;
    }
}

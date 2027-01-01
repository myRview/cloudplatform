package com.cloudplatform.backend.service.impl;

import cn.hutool.core.util.PhoneUtil;
import cn.hutool.core.util.StrUtil;
import com.cloudplatform.backend.cache.RedisCache;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.constant.VerifyCodeConst;
import com.cloudplatform.backend.dto.SendVerifyCodeRequest;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mq.RabbitMqHelper;
import com.cloudplatform.backend.mq.VerifyCodeMessage;
import com.cloudplatform.backend.service.VerifyCodeService;
import com.cloudplatform.backend.utils.EmailUtil;
import com.cloudplatform.backend.utils.MaskUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * 验证码发送服务实现：仅负责参数校验、发送频率限制与消息投递。
 */
@Slf4j
@Service
public class VerifyCodeServiceImpl implements VerifyCodeService {

    @Autowired
    private RabbitMqHelper rabbitMqHelper;

    @Autowired
    private RedisCache redisCache;

    @Override
    public void sendCode(SendVerifyCodeRequest request) {
        String target = request.getTarget();
        if (StrUtil.isBlank(target) || request.getType() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "接收目标和类型不能为空");
        }

        if (VerifyCodeConst.CodeType.EMAIL.equals(request.getType())) {
            if (!EmailUtil.isValidEmail(target)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "请输入正确的邮箱");
            }
        } else if (VerifyCodeConst.CodeType.PHONE.equals(request.getType())) {
            if (!PhoneUtil.isPhone(target)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "请输入正确的手机号");
            }
        }

        // 同一目标同一场景发送间隔限制，防止接口被刷
        String limitKey = VerifyCodeConst.LIMIT_KEY_PREFIX + request.getType() + ":" + target;
        Boolean first = redisCache.setIfAbsent(limitKey, "1", Duration.ofSeconds(VerifyCodeConst.SEND_INTERVAL_SECONDS));
        if (!Boolean.TRUE.equals(first)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "验证码发送过于频繁，请稍后再试");
        }

        String messageId = UUID.randomUUID().toString();
        try {
            rabbitMqHelper.send(VerifyCodeConst.EXCHANGE, VerifyCodeConst.ROUTING_KEY,
                    new VerifyCodeMessage(target, request.getType(), System.currentTimeMillis()), messageId);
        } catch (Exception e) {
            // 投递失败释放限流键，允许用户立即重试
            redisCache.delete(limitKey);
            log.error("验证码消息投递失败, target={}, messageId={}", maskTarget(request), messageId, e);
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "验证码发送失败，请稍后重试");
        }
        log.info("验证码发送请求已投递, target={}, messageId={}", maskTarget(request), messageId);
    }


    private static String maskTarget(SendVerifyCodeRequest request) {
        String target = request.getTarget();
        return VerifyCodeConst.CodeType.EMAIL.equals(request.getType()) ? MaskUtil.maskEmail(target) : MaskUtil.maskPhone(target);
    }
}

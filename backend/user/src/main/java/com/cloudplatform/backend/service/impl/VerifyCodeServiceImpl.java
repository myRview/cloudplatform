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
import com.cloudplatform.backend.service.CaptchaService;
import com.cloudplatform.backend.service.VerifyCodeService;
import com.cloudplatform.backend.utils.EmailUtil;
import com.cloudplatform.backend.utils.MaskUtil;
import com.cloudplatform.backend.utils.RequestInfoUtil;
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

    @Autowired
    private CaptchaService captchaService;

    @Override
    public void sendCode(SendVerifyCodeRequest request) {
        String target = request.getTarget();
        if (StrUtil.isBlank(target) || request.getType() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "接收目标和类型不能为空");
        }
        // 发送短信/邮件验证码前先校验一次性图形验证码，防止接口被脚本刷取
        captchaService.verifyAndConsume(request.getCaptchaKey(), request.getCaptchaCode());

        if (VerifyCodeConst.CodeType.EMAIL.equals(request.getType())) {
            if (!EmailUtil.isValidEmail(target)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "请输入正确的邮箱");
            }
        } else if (VerifyCodeConst.CodeType.PHONE.equals(request.getType())) {
            if (!PhoneUtil.isPhone(target)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "请输入正确的手机号");
            }
        }

        String clientIp = RequestInfoUtil.getClientIp();
        if (StrUtil.isBlank(clientIp)) {
            clientIp = "unknown";
        }
        String ipDayLimitKey = VerifyCodeConst.IP_DAY_LIMIT_KEY_PREFIX + clientIp;
        String ipTargetLimitKey = VerifyCodeConst.IP_LIMIT_KEY_PREFIX + clientIp + ":" + target;
        Duration ipWindow = Duration.ofSeconds(VerifyCodeConst.IP_LIMIT_WINDOW_SECONDS);

        // IP 维度总次数限制：防止轮换目标批量轰炸邮箱/短信通道
        Long ipDayCount = redisCache.increment(ipDayLimitKey, 1);
        if (ipDayCount == null) {
            // Redis 异常时拒绝发送，避免限流失效（与 setIfAbsent 的降级策略保持一致）
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "验证码发送失败，请稍后重试");
        }
        if (ipDayCount == 1L) {
            redisCache.expire(ipDayLimitKey, ipWindow);
        }
        if (ipDayCount > VerifyCodeConst.IP_DAILY_MAX_SENDS) {
            redisCache.decrement(ipDayLimitKey, 1);
            log.warn("验证码 IP 当日总量超限, ip={}, limit={}", clientIp, VerifyCodeConst.IP_DAILY_MAX_SENDS);
            throw new BusinessException(ResultCode.PARAM_ERROR, "当前网络发送验证码过于频繁，请 24 小时后再试");
        }

        // 同一 IP 对同一目标的发送次数限制
        Long ipTargetCount = redisCache.increment(ipTargetLimitKey, 1);
        if (ipTargetCount == null) {
            redisCache.decrement(ipDayLimitKey, 1);
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "验证码发送失败，请稍后重试");
        }
        if (ipTargetCount == 1L) {
            redisCache.expire(ipTargetLimitKey, ipWindow);
        }
        if (ipTargetCount > VerifyCodeConst.IP_TARGET_DAILY_MAX_SENDS) {
            redisCache.decrement(ipDayLimitKey, 1);
            redisCache.decrement(ipTargetLimitKey, 1);
            log.warn("验证码 IP-目标当日次数超限, ip={}, target={}, limit={}",
                    clientIp, maskTarget(request), VerifyCodeConst.IP_TARGET_DAILY_MAX_SENDS);
            throw new BusinessException(ResultCode.PARAM_ERROR, "该目标当日验证码发送次数已达上限，请 24 小时后再试");
        }

        // 同一目标同一场景发送间隔限制，防止接口被刷
        String limitKey = VerifyCodeConst.LIMIT_KEY_PREFIX + request.getType() + ":" + target;
        Boolean first = redisCache.setIfAbsent(limitKey, "1", Duration.ofSeconds(VerifyCodeConst.SEND_INTERVAL_SECONDS));
        if (!Boolean.TRUE.equals(first)) {
            // 未实际投递，回滚 IP 计数，仅真正发送才计入配额
            redisCache.decrement(ipDayLimitKey, 1);
            redisCache.decrement(ipTargetLimitKey, 1);
            throw new BusinessException(ResultCode.PARAM_ERROR, "验证码发送过于频繁，请稍后再试");
        }

        String messageId = UUID.randomUUID().toString();
        try {
            rabbitMqHelper.send(VerifyCodeConst.EXCHANGE, VerifyCodeConst.ROUTING_KEY,
                    new VerifyCodeMessage(target, request.getType(), System.currentTimeMillis()), messageId);
        } catch (Exception e) {
            // 投递失败释放限流键并回滚 IP 计数，允许用户立即重试
            redisCache.delete(limitKey);
            redisCache.decrement(ipDayLimitKey, 1);
            redisCache.decrement(ipTargetLimitKey, 1);
            log.error("验证码消息投递失败, target={}, messageId={}", maskTarget(request), messageId, e);
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "验证码发送失败，请稍后重试");
        }
        log.info("验证码发送请求已投递, target={}, ip={}, messageId={}", maskTarget(request), clientIp, messageId);
    }


    private static String maskTarget(SendVerifyCodeRequest request) {
        String target = request.getTarget();
        return VerifyCodeConst.CodeType.EMAIL.equals(request.getType()) ? MaskUtil.maskEmail(target) : MaskUtil.maskPhone(target);
    }
}

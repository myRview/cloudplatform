package com.cloudplatform.backend.consumer;

import cn.hutool.core.util.StrUtil;
import com.cloudplatform.backend.cache.RedisCache;
import com.cloudplatform.backend.constant.VerifyCodeConst;
import com.cloudplatform.backend.mq.RabbitMqHelper;
import com.cloudplatform.backend.mq.VerifyCodeMessage;
import com.cloudplatform.backend.utils.MaskUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;

/**
 * 验证码发送消费者。
 *
 * <p>当前未接入短信/邮件发送服务：使用安全随机数生成验证码写入 Redis（有效期
 * {@link VerifyCodeConst#CODE_TTL_SECONDS} 秒），并在日志中输出以模拟发送。
 */
@Slf4j
@Component
public class VerifyCodeConsumer {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int CODE_BOUND = (int) Math.pow(10, VerifyCodeConst.CODE_LENGTH);
    private static final String CODE_FORMAT = "%0" + VerifyCodeConst.CODE_LENGTH + "d";

    @Autowired
    private RabbitMqHelper rabbitMqHelper;

    @Autowired
    private RedisCache redisCache;

    @RabbitListener(queues = VerifyCodeConst.QUEUE)
    public void onVerifyCodeMessage(Message message) {
        VerifyCodeMessage payload;
        try {
            payload = rabbitMqHelper.parse(message, VerifyCodeMessage.class);
        } catch (Exception e) {
            // 消息格式损坏，记录后丢弃，避免反复重入队
            log.error("验证码消息解析失败，已丢弃, messageId={}", messageId(message), e);
            return;
        }
        if (payload == null || StrUtil.isBlank(payload.getTarget()) || payload.getType() == null) {
            log.warn("验证码消息内容不完整，已丢弃, messageId={}, payload={}", messageId(message), payload);
            return;
        }

        String code = String.format(CODE_FORMAT, SECURE_RANDOM.nextInt(CODE_BOUND));
        String key = VerifyCodeConst.CODE_KEY_PREFIX + payload.getType() + ":" + payload.getTarget();
        redisCache.set(key, code, Duration.ofSeconds(VerifyCodeConst.CODE_TTL_SECONDS));

        // TODO 接入真实短信/邮件发送服务后改为调用发送通道，并移除日志中的验证码明文
        log.info("[模拟发送验证码]target={}, code={}, 有效期={}秒", maskTarget(payload), code, VerifyCodeConst.CODE_TTL_SECONDS);
    }

    private static String messageId(Message message) {
        return message.getMessageProperties() == null
                ? null : message.getMessageProperties().getMessageId();
    }

    private static String maskTarget(VerifyCodeMessage request) {
        String target = request.getTarget();
        return VerifyCodeConst.CodeType.EMAIL.equals(request.getType()) ? MaskUtil.maskEmail(target) : MaskUtil.maskPhone(target);
    }
}

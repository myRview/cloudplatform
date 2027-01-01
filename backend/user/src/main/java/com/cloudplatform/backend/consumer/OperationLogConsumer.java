package com.cloudplatform.backend.consumer;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudplatform.backend.constant.OperationLogConst;
import com.cloudplatform.backend.entity.LoginLogEntity;
import com.cloudplatform.backend.entity.SensitiveAccessLogEntity;
import com.cloudplatform.backend.mapper.LoginLogMapper;
import com.cloudplatform.backend.mapper.SensitiveAccessLogMapper;
import com.cloudplatform.backend.mq.LoginLogMessage;
import com.cloudplatform.backend.mq.RabbitMqHelper;
import com.cloudplatform.backend.mq.SensitiveAccessLogMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 操作日志消费者：异步落库登录日志与敏感信息访问留痕。
 *
 * <p>两类日志均以消息 ID 作为幂等键（依赖表 message_id 唯一索引及插入前查重），
 * 重复投递时忽略；解析失败或落库失败仅记录日志、不重新入队，避免坏消息循环。
 */
@Slf4j
@Component
public class OperationLogConsumer {

    @Autowired
    private RabbitMqHelper rabbitMqHelper;

    @Autowired
    private LoginLogMapper loginLogMapper;

    @Autowired
    private SensitiveAccessLogMapper sensitiveAccessLogMapper;

    @RabbitListener(queues = OperationLogConst.LOGIN_LOG_QUEUE)
    public void onLoginLogMessage(Message message) {
        LoginLogMessage payload;
        try {
            payload = rabbitMqHelper.parse(message, LoginLogMessage.class);
        } catch (Exception e) {
            log.error("登录日志消息解析失败，已丢弃, messageId={}", messageId(message), e);
            return;
        }
        if (payload == null) {
            log.warn("登录日志消息为空，已丢弃, messageId={}", messageId(message));
            return;
        }
        if (StrUtil.isNotBlank(payload.getMessageId()) && loginLogExists(payload.getMessageId())) {
            log.debug("登录日志消息重复，已忽略, messageId={}", payload.getMessageId());
            return;
        }
        try {
            LoginLogEntity entity = new LoginLogEntity();
            entity.setMessageId(payload.getMessageId());
            entity.setUserId(payload.getUserId());
            entity.setUsername(payload.getUsername());
            entity.setLoginIdentify(payload.getLoginIdentify());
            entity.setClientIp(payload.getClientIp());
            entity.setUserAgent(payload.getUserAgent());
            entity.setStatus(payload.getStatus() == null ? 0 : payload.getStatus());
            entity.setFailureReason(payload.getFailureReason());
            entity.setCreateTime(toLocalDateTime(payload.getLoginTime()));
            loginLogMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            log.debug("登录日志消息重复（唯一索引冲突），已忽略, messageId={}", payload.getMessageId());
        } catch (Exception e) {
            log.error("登录日志落库失败, messageId={}", payload.getMessageId(), e);
        }
    }

    @RabbitListener(queues = OperationLogConst.SENSITIVE_LOG_QUEUE)
    public void onSensitiveAccessLogMessage(Message message) {
        SensitiveAccessLogMessage payload;
        try {
            payload = rabbitMqHelper.parse(message, SensitiveAccessLogMessage.class);
        } catch (Exception e) {
            log.error("敏感信息留痕消息解析失败，已丢弃, messageId={}", messageId(message), e);
            return;
        }
        if (payload == null || payload.getOperatorId() == null || payload.getTargetUserId() == null) {
            log.warn("敏感信息留痕消息内容不完整，已丢弃, messageId={}, payload={}", messageId(message), payload);
            return;
        }
        if (StrUtil.isNotBlank(payload.getMessageId()) && sensitiveLogExists(payload.getMessageId())) {
            log.debug("敏感信息留痕消息重复，已忽略, messageId={}", payload.getMessageId());
            return;
        }
        try {
            SensitiveAccessLogEntity entity = new SensitiveAccessLogEntity();
            entity.setMessageId(payload.getMessageId());
            entity.setOperatorId(payload.getOperatorId());
            entity.setOperatorUsername(payload.getOperatorUsername());
            entity.setTargetUserId(payload.getTargetUserId());
            entity.setTargetUsername(payload.getTargetUsername());
            entity.setFields(payload.getFields());
            entity.setClientIp(payload.getClientIp());
            entity.setUserAgent(payload.getUserAgent());
            entity.setCreateTime(toLocalDateTime(payload.getAccessTime()));
            sensitiveAccessLogMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            log.debug("敏感信息留痕消息重复（唯一索引冲突），已忽略, messageId={}", payload.getMessageId());
        } catch (Exception e) {
            log.error("敏感信息留痕落库失败, messageId={}", payload.getMessageId(), e);
        }
    }

    private boolean loginLogExists(String messageId) {
        return loginLogMapper.selectCount(new LambdaQueryWrapper<LoginLogEntity>()
                .eq(LoginLogEntity::getMessageId, messageId)) > 0;
    }

    private boolean sensitiveLogExists(String messageId) {
        return sensitiveAccessLogMapper.selectCount(new LambdaQueryWrapper<SensitiveAccessLogEntity>()
                .eq(SensitiveAccessLogEntity::getMessageId, messageId)) > 0;
    }

    private static LocalDateTime toLocalDateTime(Long millis) {
        return millis == null || millis <= 0
                ? LocalDateTime.now()
                : LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
    }

    private static String messageId(Message message) {
        return message.getMessageProperties() == null
                ? null : message.getMessageProperties().getMessageId();
    }
}

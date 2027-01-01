package com.cloudplatform.backend.mq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RabbitMQ 消息收发通用封装，供所有模块共享。
 *
 * <p>消息体统一序列化为 UTF-8 JSON 字符串（contentType=application/json），
 * 与 {@code RedisCache} 保持一致的 JSON 约定，避免 JDK 序列化带来的跨服务类型耦合。
 *
 * <p>发送失败会记录日志并向上抛出原始异常，由调用方决定重试或事务回滚，不静默吞掉消息。
 * 发送确认与不可路由回退需配合配置：
 * {@code spring.rabbitmq.publisher-confirm-type=correlated}、
 * {@code spring.rabbitmq.publisher-returns=true}。
 */
@Component
public class RabbitMqHelper {

    private static final Logger log = LoggerFactory.getLogger(RabbitMqHelper.class);

    /** 默认交换机（AMQP default exchange，routingKey 即队列名） */
    public static final String DEFAULT_EXCHANGE = "";
    public static final String HEADER_X_DELAY = "x-delay";

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public RabbitMqHelper(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    // ==================== 发送 ====================

    /** 发送至默认交换机，routingKey 即目标队列名 */
    public void send(String routingKey, Object payload) {
        send(DEFAULT_EXCHANGE, routingKey, payload, SendOptions.defaults(), null);
    }

    public void send(String exchange, String routingKey, Object payload) {
        send(exchange, routingKey, payload, SendOptions.defaults(), null);
    }

    public void send(String exchange, String routingKey, Object payload, SendOptions options) {
        send(exchange, routingKey, payload, options, null);
    }

    /** 携带业务 messageId 发送，便于发布确认回调关联业务单据 */
    public void send(String exchange, String routingKey, Object payload, String messageId) {
        send(exchange, routingKey, payload, SendOptions.defaults(),
                messageId == null ? null : new CorrelationData(messageId));
    }

    public void send(String exchange, String routingKey, Object payload,
                     SendOptions options, CorrelationData correlationData) {
        Assert.notNull(exchange, "exchange 不能为 null");
        Assert.hasText(routingKey, "routingKey 不能为空");
        Message message = buildMessage(payload, options);
        try {
            if (correlationData == null) {
                rabbitTemplate.send(exchange, routingKey, message);
            } else {
                rabbitTemplate.send(exchange, routingKey, message, correlationData);
            }
        } catch (Exception e) {
            log.error("RabbitMQ 消息发送失败, exchange={}, routingKey={}", exchange, routingKey, e);
            throw e;
        }
    }

    /** 延迟消息（需服务端安装 rabbitmq_delayed_message_exchange 插件，交换机类型为 x-delayed-message） */
    public void sendWithDelay(String exchange, String routingKey, Object payload, long delayMillis) {
        send(exchange, routingKey, payload, SendOptions.builder().delayMillis(delayMillis).build());
    }

    /** 单条消息 TTL（毫秒）；配合死信交换机可实现延迟队列 */
    public void sendWithTtl(String exchange, String routingKey, Object payload, long ttlMillis) {
        send(exchange, routingKey, payload, SendOptions.builder().ttlMillis(ttlMillis).build());
    }

    /**
     * 请求-应答模式（RPC）。
     * 应答超时由 spring.rabbitmq.template.reply-timeout 全局控制，消费端需回传 replyTo 与 correlationId。
     */
    public <T> T sendAndReceive(String exchange, String routingKey, Object payload, Class<T> type) {
        Assert.notNull(exchange, "exchange 不能为 null");
        Assert.hasText(routingKey, "routingKey 不能为空");
        Message reply = rabbitTemplate.sendAndReceive(exchange, routingKey,
                buildMessage(payload, SendOptions.defaults()));
        return parse(reply, type);
    }

    // ==================== 接收与反序列化 ====================

    /** 拉模式取一条原始消息，手动 ack 场景使用 */
    public Message receive(String queueName) {
        Assert.hasText(queueName, "queueName 不能为空");
        try {
            return rabbitTemplate.receive(queueName);
        } catch (Exception e) {
            log.error("RabbitMQ 消息接收失败, queue={}", queueName, e);
            throw e;
        }
    }

    public <T> T parse(Message message, Class<T> type) {
        if (message == null || message.getBody() == null || type == null) {
            return null;
        }
        try {
            return objectMapper.readValue(message.getBody(), type);
        } catch (Exception e) {
            log.error("RabbitMQ 消息反序列化失败, messageId={}", messageId(message), e);
            throw new IllegalArgumentException("RabbitMQ 消息反序列化失败", e);
        }
    }

    public <T> T parse(Message message, TypeReference<T> type) {
        if (message == null || message.getBody() == null || type == null) {
            return null;
        }
        try {
            return objectMapper.readValue(message.getBody(), type);
        } catch (Exception e) {
            log.error("RabbitMQ 消息反序列化失败, messageId={}", messageId(message), e);
            throw new IllegalArgumentException("RabbitMQ 消息反序列化失败", e);
        }
    }

    /** 拉模式取一条消息并按目标类型反序列化，队列为空时返回 null */
    public <T> T receiveAndParse(String queueName, Class<T> type) {
        return parse(receive(queueName), type);
    }

    // ==================== 发布确认与回退 ====================

    /** 注册发布确认回调；注意 RabbitTemplate 仅支持单个 ConfirmCallback，重复设置会覆盖 */
    public void setConfirmCallback(RabbitTemplate.ConfirmCallback callback) {
        rabbitTemplate.setConfirmCallback(callback);
    }

    /** 注册不可路由消息回退回调（需 spring.rabbitmq.publisher-returns=true） */
    public void setReturnsCallback(RabbitTemplate.ReturnsCallback callback) {
        rabbitTemplate.setReturnsCallback(callback);
    }

    // ==================== 内部方法 ====================

    private Message buildMessage(Object payload, SendOptions options) {
        Assert.notNull(payload, "payload 不能为 null");
        SendOptions opts = options == null ? SendOptions.defaults() : options;
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalArgumentException("RabbitMQ 消息序列化失败", e);
        }

        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding(StandardCharsets.UTF_8.name());
        props.setDeliveryMode(opts.isPersistent()
                ? MessageDeliveryMode.PERSISTENT : MessageDeliveryMode.NON_PERSISTENT);
        if (opts.getTtlMillis() != null && opts.getTtlMillis() > 0) {
            props.setExpiration(String.valueOf(opts.getTtlMillis()));
        }
        if (opts.getPriority() != null) {
            props.setPriority(opts.getPriority());
        }
        Map<String, Object> headers = new LinkedHashMap<>();
        if (opts.getHeaders() != null && !opts.getHeaders().isEmpty()) {
            headers.putAll(opts.getHeaders());
        }
        if (opts.getDelayMillis() != null && opts.getDelayMillis() > 0) {
            headers.put(HEADER_X_DELAY, opts.getDelayMillis());
        }
        props.setHeaders(headers);
        return new Message(json.getBytes(StandardCharsets.UTF_8), props);
    }

    private static String messageId(Message message) {
        return message.getMessageProperties() == null
                ? null : message.getMessageProperties().getMessageId();
    }

    /** 单条消息发送选项 */
    public static final class SendOptions {
        private Long ttlMillis;
        private Long delayMillis;
        private Integer priority;
        private boolean persistent = true;
        private Map<String, Object> headers = Collections.emptyMap();

        private SendOptions() {
        }

        public static SendOptions defaults() {
            return new SendOptions();
        }

        public static Builder builder() {
            return new Builder();
        }

        public Long getTtlMillis() {
            return ttlMillis;
        }

        public Long getDelayMillis() {
            return delayMillis;
        }

        public Integer getPriority() {
            return priority;
        }

        public boolean isPersistent() {
            return persistent;
        }

        public Map<String, Object> getHeaders() {
            return headers;
        }

        public static final class Builder {
            private final SendOptions options = new SendOptions();

            public Builder ttlMillis(long ttlMillis) {
                options.ttlMillis = ttlMillis;
                return this;
            }

            public Builder delayMillis(long delayMillis) {
                options.delayMillis = delayMillis;
                return this;
            }

            public Builder priority(int priority) {
                Assert.isTrue(priority >= 0 && priority <= 9, "RabbitMQ 优先级必须在 0~9 之间");
                options.priority = priority;
                return this;
            }

            public Builder persistent(boolean persistent) {
                options.persistent = persistent;
                return this;
            }

            public Builder headers(Map<String, Object> headers) {
                options.headers = headers == null ? Collections.emptyMap() : new LinkedHashMap<>(headers);
                return this;
            }

            public SendOptions build() {
                return options;
            }
        }
    }
}

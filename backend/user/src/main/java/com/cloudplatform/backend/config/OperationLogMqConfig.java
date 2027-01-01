package com.cloudplatform.backend.config;

import com.cloudplatform.backend.constant.OperationLogConst;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 操作日志（登录日志、敏感信息访问留痕）队列与交换机声明（持久化）。
 */
@Configuration
public class OperationLogMqConfig {

    @Bean
    public DirectExchange operationLogExchange() {
        return ExchangeBuilder.directExchange(OperationLogConst.EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue loginLogQueue() {
        return QueueBuilder.durable(OperationLogConst.LOGIN_LOG_QUEUE).build();
    }

    @Bean
    public Queue sensitiveAccessLogQueue() {
        return QueueBuilder.durable(OperationLogConst.SENSITIVE_LOG_QUEUE).build();
    }

    @Bean
    public Binding loginLogBinding(@Qualifier("loginLogQueue") Queue loginLogQueue,
                                   @Qualifier("operationLogExchange") DirectExchange exchange) {
        return BindingBuilder.bind(loginLogQueue).to(exchange).with(OperationLogConst.LOGIN_LOG_ROUTING_KEY);
    }

    @Bean
    public Binding sensitiveAccessLogBinding(@Qualifier("sensitiveAccessLogQueue") Queue sensitiveAccessLogQueue,
                                             @Qualifier("operationLogExchange") DirectExchange exchange) {
        return BindingBuilder.bind(sensitiveAccessLogQueue).to(exchange)
                .with(OperationLogConst.SENSITIVE_LOG_ROUTING_KEY);
    }
}

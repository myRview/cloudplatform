package com.cloudplatform.backend.config;

import com.cloudplatform.backend.constant.VerifyCodeConst;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 验证码发送队列与交换机声明（持久化）。
 */
@Configuration
public class VerifyCodeMqConfig {

    @Bean
    public DirectExchange verifyCodeExchange() {
        return ExchangeBuilder.directExchange(VerifyCodeConst.EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue verifyCodeQueue() {
        return QueueBuilder.durable(VerifyCodeConst.QUEUE).build();
    }

    @Bean
    public Binding verifyCodeBinding(@Qualifier("verifyCodeQueue") Queue queue,
                                     @Qualifier("verifyCodeExchange") DirectExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with(VerifyCodeConst.ROUTING_KEY);
    }
}

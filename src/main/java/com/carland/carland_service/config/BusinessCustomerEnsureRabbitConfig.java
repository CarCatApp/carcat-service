package com.carland.carland_service.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(BusinessCustomerEnsureRabbitProperties.class)
public class BusinessCustomerEnsureRabbitConfig {

    @Bean
    DirectExchange businessCustomerEnsureExchange(BusinessCustomerEnsureRabbitProperties props) {
        return new DirectExchange(props.getExchange(), true, false);
    }

    @Bean
    Queue businessCustomerEnsureWorkQueue(BusinessCustomerEnsureRabbitProperties props) {
        return QueueBuilder.durable(props.getQueue()).build();
    }

    @Bean
    Queue businessCustomerEnsureRetryQueue(BusinessCustomerEnsureRabbitProperties props) {
        return QueueBuilder.durable(props.getRetryQueue())
                .withArgument("x-message-ttl", props.getRetryDelayMs())
                .withArgument("x-dead-letter-exchange", props.getExchange())
                .withArgument("x-dead-letter-routing-key", props.getRoutingKey())
                .build();
    }

    @Bean
    Queue businessCustomerEnsureDlq(BusinessCustomerEnsureRabbitProperties props) {
        return QueueBuilder.durable(props.getDlq()).build();
    }

    @Bean
    Binding businessCustomerEnsureWorkBinding(Queue businessCustomerEnsureWorkQueue,
                                              DirectExchange businessCustomerEnsureExchange,
                                              BusinessCustomerEnsureRabbitProperties props) {
        return BindingBuilder.bind(businessCustomerEnsureWorkQueue)
                .to(businessCustomerEnsureExchange)
                .with(props.getRoutingKey());
    }

    @Bean
    Binding businessCustomerEnsureRetryBinding(Queue businessCustomerEnsureRetryQueue,
                                               DirectExchange businessCustomerEnsureExchange,
                                               BusinessCustomerEnsureRabbitProperties props) {
        return BindingBuilder.bind(businessCustomerEnsureRetryQueue)
                .to(businessCustomerEnsureExchange)
                .with(props.getRetryRoutingKey());
    }

    @Bean
    Binding businessCustomerEnsureDlqBinding(Queue businessCustomerEnsureDlq,
                                             DirectExchange businessCustomerEnsureExchange,
                                             BusinessCustomerEnsureRabbitProperties props) {
        return BindingBuilder.bind(businessCustomerEnsureDlq)
                .to(businessCustomerEnsureExchange)
                .with(props.getDlqRoutingKey());
    }
}

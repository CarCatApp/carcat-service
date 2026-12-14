package com.carland.carland_service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "carland.business-customer-ensure")
public class BusinessCustomerEnsureRabbitProperties {
    private String exchange = "business.customer.ensure";
    private String queue = "business.customer.ensure.work";
    private String routingKey = "ensure";
    private String retryQueue = "business.customer.ensure.retry";
    private String retryRoutingKey = "ensure.retry";
    private String dlq = "business.customer.ensure.dlq";
    private String dlqRoutingKey = "ensure.dlq";
    private long retryDelayMs = 15_000L;
    private int maxAttempts = 40;
}

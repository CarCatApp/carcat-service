package com.carland.carland_service.messaging;

import com.carland.carland_service.config.BusinessCustomerEnsureRabbitProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class BusinessCustomerEnsurePublisher {

    private final RabbitTemplate rabbitTemplate;
    private final BusinessCustomerEnsureRabbitProperties props;
    private final ObjectMapper objectMapper;

    public void publish(Long businessUserId, String phoneNumber, String name, String taxNumber, String acceptLanguage) {
        if (businessUserId == null || phoneNumber == null || phoneNumber.isBlank()) {
            return;
        }
        publishMessage(new EnsureBusinessCustomerMessage(
                businessUserId,
                phoneNumber.trim(),
                blankToNull(name),
                blankToNull(taxNumber),
                acceptLanguage == null || acceptLanguage.isBlank() ? "az" : acceptLanguage,
                0));
    }

    public void publishRetry(EnsureBusinessCustomerMessage message) {
        if (message == null) {
            return;
        }
        send(props.getRetryRoutingKey(), message.nextAttempt());
    }

    public void publishDlq(EnsureBusinessCustomerMessage message) {
        if (message == null) {
            return;
        }
        send(props.getDlqRoutingKey(), message);
    }

    private void publishMessage(EnsureBusinessCustomerMessage message) {
        send(props.getRoutingKey(), message);
    }

    private void send(String routingKey, EnsureBusinessCustomerMessage message) {
        try {
            byte[] body = objectMapper.writeValueAsBytes(message);
            Message amqp = MessageBuilder.withBody(body)
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .build();
            rabbitTemplate.send(props.getExchange(), routingKey, amqp);
            log.info("[business-customer-ensure] queued routingKey={} businessUserId={} phone={} attempt={}",
                    routingKey, message.businessUserId(), message.phoneNumber(), message.attempt());
        } catch (Exception e) {
            log.warn("[business-customer-ensure] queue publish failed businessUserId={} routingKey={}: {}",
                    message.businessUserId(), routingKey, e.toString());
        }
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}

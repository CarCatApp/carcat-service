package com.carland.carland_service.messaging;

import com.carland.carland_service.config.BusinessCustomerEnsureRabbitProperties;
import com.carland.carland_service.service.BusinessCustomerEnsureService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class BusinessCustomerEnsureConsumer {

    private final ObjectMapper objectMapper;
    private final BusinessCustomerEnsureService businessCustomerEnsureService;
    private final BusinessCustomerEnsurePublisher publisher;
    private final BusinessCustomerEnsureRabbitProperties props;

    @RabbitListener(queues = "${carland.business-customer-ensure.queue}")
    public void onMessage(Message message) {
        EnsureBusinessCustomerMessage payload;
        try {
            payload = objectMapper.readValue(message.getBody(), EnsureBusinessCustomerMessage.class);
        } catch (Exception e) {
            log.error("[business-customer-ensure] bad payload, dropping: {}", e.toString());
            return;
        }
        if (payload == null || payload.businessUserId() == null
                || payload.phoneNumber() == null || payload.phoneNumber().isBlank()) {
            log.error("[business-customer-ensure] incomplete payload, dropping");
            return;
        }

        try {
            businessCustomerEnsureService.ensure(
                    payload.businessUserId(),
                    payload.phoneNumber(),
                    payload.name(),
                    payload.taxNumber(),
                    payload.acceptLanguage());
            if (businessCustomerEnsureService.hasActive(payload.businessUserId(), payload.phoneNumber())) {
                log.info("[business-customer-ensure] done businessUserId={} attempt={}",
                        payload.businessUserId(), payload.attempt());
                return;
            }
            log.warn("[business-customer-ensure] still missing after ensure businessUserId={} attempt={}",
                    payload.businessUserId(), payload.attempt());
            scheduleRetryOrDlq(payload);
        } catch (Exception e) {
            log.warn("[business-customer-ensure] ensure failed businessUserId={} attempt={}: {}",
                    payload.businessUserId(), payload.attempt(), e.toString());
            scheduleRetryOrDlq(payload);
        }
    }

    private void scheduleRetryOrDlq(EnsureBusinessCustomerMessage payload) {
        int nextAttempt = payload.attempt() + 1;
        if (nextAttempt >= props.getMaxAttempts()) {
            log.error("[business-customer-ensure] max attempts reached, DLQ businessUserId={} phone={} attempts={}",
                    payload.businessUserId(), payload.phoneNumber(), nextAttempt);
            publisher.publishDlq(payload.nextAttempt());
            return;
        }
        publisher.publishRetry(payload);
    }
}

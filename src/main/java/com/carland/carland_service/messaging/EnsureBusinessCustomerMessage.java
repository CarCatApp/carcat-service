package com.carland.carland_service.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EnsureBusinessCustomerMessage(
        Long businessUserId,
        String phoneNumber,
        String name,
        String taxNumber,
        String acceptLanguage,
        int attempt
) {
    public EnsureBusinessCustomerMessage nextAttempt() {
        return new EnsureBusinessCustomerMessage(
                businessUserId, phoneNumber, name, taxNumber, acceptLanguage, attempt + 1);
    }
}

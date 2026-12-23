package com.carland.carland_service.service;

import com.carland.carland_service.digitalhistory.DigitalHistoryIssuer;
import com.carland.carland_service.digitalhistory.DigitalHistoryPaths;
import com.carland.carland_service.digitalhistory.DigitalHistoryTokens;
import com.carland.carland_service.dto.response.DigitalHistoryLinkResponse;
import com.carland.carland_service.entity.BusinessCustomer;
import com.carland.carland_service.entity.Car;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class BusinessDigitalHistoryService {

    private final BusinessCustomerResolver businessCustomerResolver;
    private final DigitalHistoryTokens tokens;
    private final DigitalHistoryIssuer issuer;
    private final String publicBaseUrl;

    public BusinessDigitalHistoryService(
            BusinessCustomerResolver businessCustomerResolver,
            DigitalHistoryTokens tokens,
            DigitalHistoryIssuer issuer,
            @Value("${digital-history.public-base-url}") String publicBaseUrl) {
        this.businessCustomerResolver = businessCustomerResolver;
        this.tokens = tokens;
        this.issuer = issuer;
        this.publicBaseUrl = publicBaseUrl;
    }

    public DigitalHistoryLinkResponse link(Long carId, String phoneNumber, String businessUserId,
                                           String acceptLanguage, boolean includeAmounts) {
        BusinessCustomer owner = businessCustomerResolver.requireOwner(phoneNumber, businessUserId, acceptLanguage);
        Car car = businessCustomerResolver.requireCar(carId, owner, acceptLanguage);
        String language = owner.getNotificationLanguage();
        if (language == null || language.isBlank()) {
            language = acceptLanguage;
        }
        String token = tokens.sign(issuer.issue(car.getCarId(), language, includeAmounts));
        return DigitalHistoryLinkResponse.builder()
                .url(DigitalHistoryPaths.base(publicBaseUrl) + DigitalHistoryPaths.PDF + "?jwt=" + token)
                .expiresInSeconds(tokens.shareSeconds())
                .build();
    }
}

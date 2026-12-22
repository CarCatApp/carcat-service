package com.carland.carland_service.controller;

import com.carland.carland_service.dto.response.DigitalHistoryLinkResponse;
import com.carland.carland_service.service.BusinessDigitalHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/business/car")
@RequiredArgsConstructor
public class BusinessDigitalHistoryController {

    private final BusinessDigitalHistoryService businessDigitalHistoryService;

    @PostMapping("/{carId}/digital-history/link")
    public DigitalHistoryLinkResponse link(
            @PathVariable Long carId,
            @RequestHeader("phoneNumber") String phoneNumber,
            @RequestHeader("X-Business-User-Id") String businessUserId,
            @RequestHeader("Accept-Language") String acceptLanguage,
            @RequestParam(name = "includeAmounts", defaultValue = "true") boolean includeAmounts) {
        return businessDigitalHistoryService.link(
                carId, phoneNumber, businessUserId, acceptLanguage, includeAmounts);
    }
}

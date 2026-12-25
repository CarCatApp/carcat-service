package com.carland.carland_service.controller;

import com.carland.carland_service.dto.response.DigitalHistoryLinkResponse;
import com.carland.carland_service.dto.response.VisitHistoryResponse;
import com.carland.carland_service.service.BusinessDigitalHistoryService;
import com.carland.carland_service.service.BusinessServiceHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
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
    private final BusinessServiceHistoryService businessServiceHistoryService;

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

    @GetMapping("/{carId}/service-history")
    public VisitHistoryResponse history(
            @PathVariable Long carId,
            @RequestHeader("phoneNumber") String phoneNumber,
            @RequestHeader("X-Business-User-Id") String businessUserId,
            @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessServiceHistoryService.history(carId, phoneNumber, businessUserId, acceptLanguage);
    }
}

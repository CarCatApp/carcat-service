package com.carland.carland_service.controller;

import com.carland.carland_service.dto.booking.BranchChatCatalogResponse;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.service.BranchChatCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * tr: Mobil hazır mesaj listesi. Accept-Language az, en veya ru seçer. Başka dil AZ döner.
 * en: Mobile canned-message list. Accept-Language picks az, en or ru. Any other language returns AZ.
 */
@RestController
@RequiredArgsConstructor
public class BranchChatCatalogController {

    private final BranchChatCatalogService branchChatCatalogService;

    @GetMapping("/api/v1/booking/chat-catalog")
    public BranchChatCatalogResponse list(
            @RequestHeader("X-User-Id") String userIdHeader,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        parseUserId(userIdHeader);
        return branchChatCatalogService.list(acceptLanguage);
    }

    private static Long parseUserId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw MissingFieldException.required("X-User-Id");
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            throw MissingFieldException.required("X-User-Id");
        }
    }
}

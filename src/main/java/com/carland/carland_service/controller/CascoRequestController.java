package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.CascoRequestBody;
import com.carland.carland_service.dto.response.CascoRequestResponse;
import com.carland.carland_service.entity.CascoRequest;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.service.CascoRequestService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * tr: Müştəri kasko yenilənməsi sorğusu. Body-də yalnız carId. JWT Kong-dadır.
 * en: Customer casco renewal request. Body has only carId. JWT is checked at Kong.
 */
@RestController
@RequestMapping("/api/v1/casco")
@RequiredArgsConstructor
public class CascoRequestController {

    private final CascoRequestService cascoRequestService;

    @Operation(summary = "Send a casco renewal request for one car")
    @PostMapping("/requests")
    public ResponseEntity<CascoRequestResponse> create(
            @RequestHeader("Authorization") String token,
            @RequestHeader("X-User-Id") String userIdHeader,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestBody CascoRequestBody body
    ) {
        CascoRequestResponse response = cascoRequestService.create(body, parseUserId(userIdHeader), acceptLanguage);
        if (CascoRequest.MAIL_FAILED.equals(response.getStatus())) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(response);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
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

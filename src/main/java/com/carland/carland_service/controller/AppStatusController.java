package com.carland.carland_service.controller;

import com.carland.carland_service.dto.response.AppStatusResponse;
import com.carland.carland_service.service.MaintenanceModeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/**
 * tr: PIN'den önce okunan public bakım durumu. Token yok. Dil Accept-Language, boşsa az.
 * en: Public maintenance status read before the PIN. No token. Language is Accept-Language, az when blank.
 */
@Tag(name = "app-status", description = "Public maintenance status. No JWT. Call before PIN / login.")
@RestController
@RequiredArgsConstructor
public class AppStatusController {

    private final MaintenanceModeService maintenanceModeService;

    @Operation(summary = "App maintenance status",
            description = "No JWT. maintenance=true shows the full-screen maintenance view. "
                    + "title and message follow Accept-Language (en, otherwise az). "
                    + "expectedEndAt is Asia/Baku ISO-8601, or null. Cached at most 10 seconds.")
    @GetMapping({"/api/v1/public/app-status", "/public/app-status"})
    public ResponseEntity<AppStatusResponse> status(
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(10, TimeUnit.SECONDS).cachePublic())
                .header("Vary", "Accept-Language")
                .body(maintenanceModeService.publicStatus(acceptLanguage));
    }
}

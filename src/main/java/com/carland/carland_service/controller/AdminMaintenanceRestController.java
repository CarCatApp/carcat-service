package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.MaintenanceUpdateRequest;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.MaintenanceModeService;
import com.carland.carland_service.service.PanelAuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * tr: Bakım anahtarını panel telefonu açar. Her kayıt feature-flag audit'e yazılır.
 * en: The panel phone toggles maintenance. Every save is written to the feature-flag audit.
 */
@Tag(name = "admin-maintenance", description = "Panel phone JWT only. Other JWTs → 403 Admin not found.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequiredArgsConstructor
public class AdminMaintenanceRestController {

    private final MaintenanceModeService maintenanceModeService;
    private final AdminAccessService adminAccessService;
    private final PanelAuditService panelAuditService;

    @Operation(summary = "Current maintenance",
            description = "Accept: application/json. Panel phone Bearer or ADMIN_ACCESS cookie.")
    @GetMapping(value = "/admin/maintenance", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> get(HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(maintenanceModeService.admin());
    }

    @Operation(summary = "Turn maintenance on or off",
            description = "enabled, titles, messages, and end time. "
                    + "Send endDate (yyyy-MM-dd) with endTime (HH:mm, Asia/Baku) or expectedEndAt. "
                    + "Blank copy falls back to the default AZ/EN texts. Takes effect within 10 seconds.")
    @PutMapping(value = "/admin/maintenance",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> put(@RequestBody MaintenanceUpdateRequest body, HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            Object saved = maintenanceModeService.update(
                    body,
                    adminAccessService.actor(request),
                    adminAccessService.auditRole(request));
            panelAuditService.record(adminAccessService.actor(request), "Bakım yeniləndi", "maintenance",
                    "app", null, Boolean.TRUE.equals(body.getEnabled()) ? "açıq" : "bağlı");
            return ResponseEntity.ok(saved);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    private ResponseEntity<?> guard(HttpServletRequest request) {
        return switch (adminAccessService.inspect(request)) {
            case MISSING, INVALID -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "JWT token required"));
            case FORBIDDEN -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Admin not found"));
            case OK -> null;
        };
    }
}

package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.AppIconCampaignWriteRequest;
import com.carland.carland_service.dto.response.AppIconCampaignAdminResponse;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.AppIconCampaignService;
import com.carland.carland_service.service.PanelAuditService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * tr: İkon kampanyası JSON. Panel telefonu gerekir. Silme yok; kapatma enabled=false.
 * en: App-icon campaign JSON. Panel phone required. No delete; disable with enabled=false.
 */
@Hidden
@RestController
@RequiredArgsConstructor
public class AdminAppIconRestController {

    private final AppIconCampaignService appIconCampaignService;
    private final AdminAccessService adminAccessService;
    private final PanelAuditService panelAuditService;

    @GetMapping(value = "/admin/app-icons", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> list(HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(appIconCampaignService.list());
    }

    @PostMapping(value = "/admin/app-icons",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> create(@RequestBody AppIconCampaignWriteRequest body, HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            AppIconCampaignAdminResponse saved = appIconCampaignService.create(
                    body, adminAccessService.actor(request));
            panelAuditService.record(adminAccessService.actor(request), "İkon kampaniyası yaradıldı", "app-icons",
                    saved.getIconKey(), null, saved.isEnabled() ? "açıq" : "bağlı");
            return ResponseEntity.ok(saved);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PutMapping(value = "/admin/app-icons/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> update(@PathVariable Long id,
                                    @RequestBody AppIconCampaignWriteRequest body,
                                    HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            AppIconCampaignAdminResponse saved = appIconCampaignService.update(
                    id, body, adminAccessService.actor(request));
            panelAuditService.record(adminAccessService.actor(request), "İkon kampaniyası yeniləndi", "app-icons",
                    saved.getIconKey(), null, saved.isEnabled() ? "açıq" : "bağlı");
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

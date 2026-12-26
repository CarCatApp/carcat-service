package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.AdminPushAudienceRequest;
import com.carland.carland_service.dto.request.AdminPushSendRequest;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.dto.response.AdminPushCampaignView;
import com.carland.carland_service.service.AdminPushCampaignService;
import com.carland.carland_service.service.PanelAuditService;
import com.carland.carland_service.service.PushPayloadTemplateService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * tr: Admin push JSON: filtre seçenekleri, kitle önizlemesi, kampanya kuyruğu ve durum.
 * en: Admin push JSON: filter options, audience preview, campaign queue and status.
 */
@Hidden
@RestController
@RequiredArgsConstructor
public class AdminPushRestController {

    private final AdminPushCampaignService adminPushCampaignService;
    private final PushPayloadTemplateService pushPayloadTemplateService;
    private final AdminAccessService adminAccessService;
    private final PanelAuditService panelAuditService;

    @GetMapping(value = "/admin/push-notifications/filters", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> filters(HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(adminPushCampaignService.filters());
    }

    @PostMapping("/admin/push-notifications/excel/export")
    public void exportExcel(
            @RequestBody(required = false) AdminPushAudienceRequest body,
            HttpServletRequest request,
            HttpServletResponse response
    ) throws IOException {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            response.setStatus(denied.getStatusCode().value());
            return;
        }
        try {
            byte[] bytes = adminPushCampaignService.exportExcel(body == null ? new AdminPushAudienceRequest() : body);
            String fileName = "push-audience-" + LocalDateTime.now()
                    .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".xlsx";
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
            response.getOutputStream().write(bytes);
        } catch (IllegalArgumentException | InvalidStatusException | MissingFieldException ex) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"" + ex.getMessage().replace("\"", "'") + "\"}");
        }
    }

    @PostMapping(value = "/admin/push-notifications/excel", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> parseExcel(
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request
    ) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            return ResponseEntity.ok(adminPushCampaignService.parseExcel(file));
        } catch (IllegalArgumentException | InvalidStatusException | MissingFieldException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping(value = "/admin/push-notifications/preview", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> preview(
            @RequestBody(required = false) AdminPushSendRequest body,
            HttpServletRequest request
    ) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            AdminPushSendRequest payload = body == null ? new AdminPushSendRequest() : body;
            return ResponseEntity.ok(adminPushCampaignService.preview(payload, payload));
        } catch (IllegalArgumentException | InvalidStatusException | MissingFieldException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping(value = "/admin/push-notifications/campaigns", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> queue(
            @RequestBody AdminPushSendRequest body,
            HttpServletRequest request
    ) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            AdminPushCampaignView queued = adminPushCampaignService.queue(body, adminAccessService.actor(request));
            panelAuditService.record(adminAccessService.actor(request), "Push göndərildi", "push",
                    queued.getTitle(), null, queued.getStatus());
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(queued);
        } catch (IllegalArgumentException | InvalidStatusException | MissingFieldException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping(value = "/admin/push-notifications/test", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> testSend(
            @RequestBody AdminPushSendRequest body,
            HttpServletRequest request
    ) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            return ResponseEntity.ok(adminPushCampaignService.testSend(body));
        } catch (IllegalArgumentException | InvalidStatusException | MissingFieldException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (com.carland.carland_service.exceptions.ResourceNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
    }

    @GetMapping(value = "/admin/push-notifications/campaigns", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> recent(HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(adminPushCampaignService.recent());
    }

    @GetMapping(value = "/admin/push-notifications/payloads", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> payloads(HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(pushPayloadTemplateService.list());
    }

    @PostMapping(value = "/admin/push-notifications/payloads", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> createPayload(
            @RequestBody(required = false) com.carland.carland_service.dto.request.PushPayloadTemplateRequest body,
            HttpServletRequest request
    ) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(pushPayloadTemplateService.create(body));
        } catch (IllegalArgumentException | InvalidStatusException | MissingFieldException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PutMapping(value = "/admin/push-notifications/payloads/{id:\\d+}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> updatePayload(
            @PathVariable Long id,
            @RequestBody(required = false) com.carland.carland_service.dto.request.PushPayloadTemplateRequest body,
            HttpServletRequest request
    ) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        try {
            return ResponseEntity.ok(pushPayloadTemplateService.update(id, body));
        } catch (IllegalArgumentException | InvalidStatusException | MissingFieldException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @DeleteMapping("/admin/push-notifications/payloads/{id:\\d+}")
    public ResponseEntity<?> deletePayload(@PathVariable Long id, HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        pushPayloadTemplateService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/admin/push-notifications/campaigns/{id:\\d+}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> one(@PathVariable Long id, HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(adminPushCampaignService.get(id));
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

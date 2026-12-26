package com.carland.carland_service.controller;

import com.carland.carland_service.entity.ReminderNoticeSettings;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.PanelAuditService;
import com.carland.carland_service.service.ReminderNoticeService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * tr: Xatırlatma mətnləri səhifəsi. Cookie. Göndərmə yoxdur.
 * en: Reminder copy page. Cookie auth. Nothing is sent.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminReminderController {

    private static final String ADMIN_URL = "https://digital-innovation.agency";

    private final AdminAccessService adminAccessService;
    private final ReminderNoticeService reminderNoticeService;
    private final PanelAuditService panelAuditService;

    @GetMapping(value = "/admin/remind-notifications", produces = MediaType.TEXT_HTML_VALUE)
    public String page(HttpServletRequest request, Model model) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        model.addAttribute("settings", reminderNoticeService.load());
        model.addAttribute("history", reminderNoticeService.history());
        return "remind-notifications";
    }

    @PostMapping(value = "/admin/remind-notifications", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<?> save(@RequestBody ReminderNoticeSettings body, HttpServletRequest request) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return ResponseEntity.status(401).body(Map.of("error", "Giriş lazımdır."));
        }
        if (body == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Boş kayıt."));
        }
        try {
            body.setId(ReminderNoticeSettings.ROW_ID);
            reminderNoticeService.save(body, adminAccessService.actor(request));
            panelAuditService.record(adminAccessService.actor(request), "Remind yeniləndi", "remind",
                    "settings", null, null);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }
}

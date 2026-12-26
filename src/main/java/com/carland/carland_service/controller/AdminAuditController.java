package com.carland.carland_service.controller;

import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.PanelAuditService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/**
 * tr: Admin panel audit listesi. Redis yok, DB.
 * en: Admin-panel audit list. No Redis, DB.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminAuditController {

    private static final String ADMIN_URL = "https://digital-innovation.agency";

    private final AdminAccessService adminAccessService;
    private final PanelAuditService panelAuditService;

    @GetMapping("/admin/audit")
    public String page(
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String section,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "1") int page,
            HttpServletRequest request,
            Model model
    ) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        Page<PanelAuditService.AuditRow> rows = panelAuditService.list(actor, section, from, to, page, 20);
        int current = rows.getNumber() + 1;
        int totalPages = Math.max(rows.getTotalPages(), 1);
        model.addAttribute("rows", rows);
        model.addAttribute("sections", panelAuditService.sectionOptions());
        model.addAttribute("filterActor", actor == null ? "" : actor);
        model.addAttribute("filterSection", section == null || section.isBlank() ? "all" : section);
        model.addAttribute("filterFrom", from);
        model.addAttribute("filterTo", to);
        model.addAttribute("currentPage", current);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("windowStart", Math.max(1, current - 2));
        model.addAttribute("windowEnd", Math.min(totalPages, current + 2));
        return "audit";
    }
}

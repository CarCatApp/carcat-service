package com.carland.carland_service.controller;

import com.carland.carland_service.entity.PanelAccount;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.AdminPanelGuardInterceptor;
import com.carland.carland_service.security.AdminSection;
import com.carland.carland_service.security.PanelHelpers;
import com.carland.carland_service.service.PanelAccountService;
import com.carland.carland_service.service.PanelAuditService;
import com.carland.carland_service.service.PanelHelperService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * tr: Süper admin başlık anahtarları. Yardımcı bu sayfayı açamaz.
 * en: Super-admin section switches. A helper cannot open this page.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminPermissionsController {

    private final AdminAccessService adminAccessService;
    private final PanelHelperService panelHelperService;
    private final PanelAccountService panelAccountService;
    private final PanelAuditService panelAuditService;

    @GetMapping("/admin/permissions")
    public String page(HttpServletRequest request, Model model) {
        if (!adminAccessService.isOwner(request)) {
            return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/?error=not_found";
        }
        PanelAccount helper = panelAccountService.helperAccount();
        model.addAttribute("rows", AdminSection.rows(panelHelperService.openKeys()));
        model.addAttribute("helperEmail", helper == null ? "—" : helper.getEmail());
        model.addAttribute("helperRole", PanelHelpers.ROLE);
        model.addAttribute("helperStatus", helper == null ? "—" : helper.getStatus());
        return "permissions";
    }

    @PostMapping("/admin/permissions")
    public String save(@RequestParam(required = false) List<String> open, HttpServletRequest request) {
        if (!adminAccessService.isOwner(request)) {
            return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/?error=not_found";
        }
        String before = String.join(", ", panelHelperService.openKeys());
        panelHelperService.saveOpen(open);
        String after = String.join(", ", panelHelperService.openKeys());
        panelAuditService.record(adminAccessService.actor(request), "Permissions yeniləndi",
                PanelAuditService.PERMISSIONS, "helper", before, after);
        return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/permissions";
    }

    @GetMapping("/admin/closed")
    public String closed(HttpServletRequest request) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/?error=not_found";
        }
        if (adminAccessService.isOwner(request)) {
            return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/cars";
        }
        return "admin-closed";
    }
}

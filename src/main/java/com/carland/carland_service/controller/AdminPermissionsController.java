package com.carland.carland_service.controller;

import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.AdminPanelGuardInterceptor;
import com.carland.carland_service.security.AdminSection;
import com.carland.carland_service.security.PanelHelpers;
import com.carland.carland_service.service.PanelHelperService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * tr: Süper admin başlık anahtarları ve yardımcı PIN. Yardımcı bu sayfayı açamaz.
 * en: Super-admin section switches and the helper PIN. A helper cannot open this page.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminPermissionsController {

    static final String PIN_ONCE = "panelHelperPinOnce";

    private final AdminAccessService adminAccessService;
    private final PanelHelperService panelHelperService;

    @GetMapping("/admin/permissions")
    public String page(HttpServletRequest request, Model model) {
        if (!adminAccessService.isOwner(request)) {
            return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/?error=not_found";
        }
        HttpSession session = request.getSession(true);
        Object pending = session.getAttribute(PIN_ONCE);
        if (pending != null) {
            session.removeAttribute(PIN_ONCE);
            model.addAttribute("freshPin", pending.toString());
        }
        String issued = panelHelperService.issueInitialPin();
        if (issued != null) {
            session.setAttribute(PIN_ONCE, issued);
            return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/permissions";
        }
        model.addAttribute("rows", AdminSection.rows(panelHelperService.openKeys()));
        model.addAttribute("helperPhone", PanelHelpers.PHONE);
        model.addAttribute("helperRole", PanelHelpers.ROLE);
        model.addAttribute("helperStatus", PanelHelpers.STATUS_ACTIVE);
        return "permissions";
    }

    @PostMapping("/admin/permissions")
    public String save(@RequestParam(required = false) List<String> open, HttpServletRequest request) {
        if (!adminAccessService.isOwner(request)) {
            return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/?error=not_found";
        }
        panelHelperService.saveOpen(open);
        return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/permissions";
    }

    @PostMapping("/admin/permissions/pin")
    public String resetPin(HttpServletRequest request) {
        if (!adminAccessService.isOwner(request)) {
            return "redirect:" + AdminPanelGuardInterceptor.ORIGIN + "/admin/?error=not_found";
        }
        String pin = panelHelperService.resetPin();
        request.getSession(true).setAttribute(PIN_ONCE, pin);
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

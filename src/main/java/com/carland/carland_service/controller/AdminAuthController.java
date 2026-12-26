package com.carland.carland_service.controller;

import com.carland.carland_service.entity.PanelAccount;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.PanelAccounts;
import com.carland.carland_service.service.PanelAccountService;
import com.carland.carland_service.service.PanelAuditService;
import com.carland.carland_service.service.PanelHelperService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * tr: Admin panel e-posta girişi, şifremi unuttum ve şifre değiştir.
 * en: Admin-panel email login, forgot password, and change password.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminAuthController {

    static final String RESET_EMAIL = "panelResetEmail";
    static final String RESET_OK = "panelResetOk";

    private static final String ADMIN_URL = "https://digital-innovation.agency";

    private final AdminAccessService adminAccessService;
    private final PanelAccountService panelAccountService;
    private final PanelHelperService panelHelperService;
    private final PanelAuditService panelAuditService;

    @GetMapping({"/admin", "/admin/"})
    public String loginPage(
            @RequestParam(required = false) String error,
            @RequestParam(required = false) String reset,
            HttpServletRequest request,
            Model model
    ) {
        String home = homeIfLoggedIn(request);
        if (home != null) {
            return home;
        }
        if (error != null) {
            model.addAttribute("error", true);
        }
        if (reset != null) {
            model.addAttribute("reset", true);
        }
        return "login";
    }

    @PostMapping("/admin/login")
    public String login(
            @RequestParam String email,
            @RequestParam String password,
            HttpServletResponse response
    ) {
        String token = panelAccountService.loginToken(email, password);
        if (token == null) {
            panelAuditService.record(email, "Giriş alınmadı", PanelAuditService.AUTH, email, null, null);
            return "redirect:" + ADMIN_URL + "/admin/?error=not_found";
        }
        panelAuditService.record(email, "Giriş", PanelAuditService.AUTH, email, null, null);
        adminAccessService.writeCookie(response, token);
        return "redirect:" + ADMIN_URL + afterLogin(email);
    }

    @GetMapping("/admin/forgot")
    public String forgotPage(HttpServletRequest request) {
        String home = homeIfLoggedIn(request);
        if (home != null) {
            return home;
        }
        return "admin-forgot";
    }

    @PostMapping("/admin/forgot")
    public String forgotSend(@RequestParam String email, HttpServletRequest request) {
        String normalized = PanelAccountService.normalizeEmail(email);
        panelAccountService.requestReset(email);
        panelAuditService.record(normalized == null ? email : normalized, "Şifrə sıfırlama istəndi",
                PanelAuditService.AUTH, normalized, null, null);
        HttpSession session = request.getSession(true);
        session.setAttribute(RESET_EMAIL, normalized == null ? "" : normalized);
        session.removeAttribute(RESET_OK);
        return "redirect:" + ADMIN_URL + "/admin/forgot/verify";
    }

    @GetMapping("/admin/forgot/verify")
    public String verifyPage(
            @RequestParam(required = false) String error,
            HttpServletRequest request,
            Model model
    ) {
        String home = homeIfLoggedIn(request);
        if (home != null) {
            return home;
        }
        if (resetEmail(request) == null) {
            return "redirect:" + ADMIN_URL + "/admin/forgot";
        }
        if (error != null) {
            model.addAttribute("error", true);
        }
        return "admin-forgot-otp";
    }

    @PostMapping("/admin/forgot/verify")
    public String verify(@RequestParam String code, HttpServletRequest request) {
        String email = resetEmail(request);
        if (email == null) {
            return "redirect:" + ADMIN_URL + "/admin/forgot";
        }
        if (!panelAccountService.verifyReset(email, code)) {
            return "redirect:" + ADMIN_URL + "/admin/forgot/verify?error=1";
        }
        request.getSession(true).setAttribute(RESET_OK, Boolean.TRUE);
        return "redirect:" + ADMIN_URL + "/admin/forgot/reset";
    }

    @GetMapping("/admin/forgot/reset")
    public String resetPage(
            @RequestParam(required = false) String error,
            HttpServletRequest request,
            Model model
    ) {
        String home = homeIfLoggedIn(request);
        if (home != null) {
            return home;
        }
        if (!resetVerified(request)) {
            return "redirect:" + ADMIN_URL + "/admin/forgot";
        }
        if (error != null) {
            model.addAttribute("error", true);
        }
        return "admin-forgot-reset";
    }

    @PostMapping("/admin/forgot/reset")
    public String reset(@RequestParam String password, HttpServletRequest request) {
        if (!resetVerified(request)) {
            return "redirect:" + ADMIN_URL + "/admin/forgot";
        }
        String email = resetEmail(request);
        if (!panelAccountService.resetPassword(email, password)) {
            return "redirect:" + ADMIN_URL + "/admin/forgot/reset?error=1";
        }
        panelAuditService.record(email, "Şifrə sıfırlandı", PanelAuditService.AUTH, email, null, null);
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(RESET_EMAIL);
            session.removeAttribute(RESET_OK);
        }
        return "redirect:" + ADMIN_URL + "/admin/?reset=1";
    }

    @GetMapping("/admin/password")
    public String passwordPage(
            @RequestParam(required = false) String error,
            @RequestParam(required = false) String ok,
            HttpServletRequest request,
            Model model
    ) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        if (error != null) {
            model.addAttribute("error", true);
        }
        if (ok != null) {
            model.addAttribute("ok", true);
        }
        return "admin-password";
    }

    @PostMapping("/admin/password")
    public String passwordSave(
            @RequestParam String currentPassword,
            @RequestParam String newPassword,
            HttpServletRequest request
    ) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        String actor = adminAccessService.actor(request);
        if (!panelAccountService.changePassword(actor, currentPassword, newPassword)) {
            return "redirect:" + ADMIN_URL + "/admin/password?error=1";
        }
        panelAuditService.record(actor, "Şifrə dəyişdi", PanelAuditService.AUTH, actor, null, null);
        return "redirect:" + ADMIN_URL + "/admin/password?ok=1";
    }

    private String homeIfLoggedIn(HttpServletRequest request) {
        if (adminAccessService.isOwner(request)) {
            return "redirect:" + ADMIN_URL + "/admin/cars";
        }
        if (adminAccessService.isHelper(request)) {
            return "redirect:" + ADMIN_URL + panelHelperService.landingPath();
        }
        return null;
    }

    private String afterLogin(String email) {
        PanelAccount row = panelAccountService.activeAccount(email);
        if (row != null && PanelAccounts.ROLE_HELPER.equalsIgnoreCase(row.getRole())) {
            return panelHelperService.landingPath();
        }
        return "/admin/cars";
    }

    private static String resetEmail(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object raw = session.getAttribute(RESET_EMAIL);
        if (raw == null) {
            return null;
        }
        String email = raw.toString();
        return email.isBlank() ? null : email;
    }

    private static boolean resetVerified(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null
                && Boolean.TRUE.equals(session.getAttribute(RESET_OK))
                && resetEmail(request) != null;
    }
}

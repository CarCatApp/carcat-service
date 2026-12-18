package com.carland.carland_service.controller;

import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.BranchChatCatalogService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * tr: Birbaşa sohbet hazır mesajları. Üç dil birden yazılır.
 * en: Canned direct-chat lines. All three languages are required.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminBranchChatCatalogController {

    private static final String ADMIN_URL = "https://digital-innovation.agency";

    private final AdminAccessService adminAccessService;
    private final BranchChatCatalogService branchChatCatalogService;

    @GetMapping(value = "/admin/branch-chat-catalog", produces = MediaType.TEXT_HTML_VALUE)
    public String page(
            @RequestParam(required = false) String error,
            HttpServletRequest request,
            Model model
    ) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        model.addAttribute("rows", branchChatCatalogService.adminList());
        model.addAttribute("error", error);
        return "branch-chat-catalog";
    }

    @PostMapping("/admin/branch-chat-catalog")
    public String create(
            @RequestParam(required = false) String textAz,
            @RequestParam(required = false) String textEn,
            @RequestParam(required = false) String textRu,
            @RequestParam(required = false) String sortOrder,
            HttpServletRequest request,
            RedirectAttributes redirect
    ) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        try {
            branchChatCatalogService.create(textAz, textEn, textRu, sortOrder);
        } catch (RuntimeException ex) {
            redirect.addAttribute("error", messageOf(ex));
        }
        return "redirect:/admin/branch-chat-catalog";
    }

    @PostMapping("/admin/branch-chat-catalog/{id}")
    public String update(
            @PathVariable Long id,
            @RequestParam(required = false) String textAz,
            @RequestParam(required = false) String textEn,
            @RequestParam(required = false) String textRu,
            @RequestParam(required = false) String sortOrder,
            HttpServletRequest request,
            RedirectAttributes redirect
    ) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        try {
            branchChatCatalogService.update(id, textAz, textEn, textRu, sortOrder);
        } catch (RuntimeException ex) {
            redirect.addAttribute("error", messageOf(ex));
        }
        return "redirect:/admin/branch-chat-catalog";
    }

    @PostMapping("/admin/branch-chat-catalog/{id}/delete")
    public String delete(@PathVariable Long id, HttpServletRequest request, RedirectAttributes redirect) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        try {
            branchChatCatalogService.delete(id);
        } catch (RuntimeException ex) {
            redirect.addAttribute("error", messageOf(ex));
        }
        return "redirect:/admin/branch-chat-catalog";
    }

    private static String messageOf(RuntimeException ex) {
        if (ex instanceof ResourceNotFoundException) {
            return "Mesaj bulunamadı.";
        }
        if (ex instanceof MissingFieldException missing) {
            String text = missing.getMessage() == null ? "" : missing.getMessage();
            if (text.contains("2000")) {
                return "Metin 2000 karakteri aşamaz.";
            }
            if (text.contains("sortOrder")) {
                return "Sıra bir sayı olmalı.";
            }
            return "AZ, EN ve RU zorunlu.";
        }
        return "Kayıt yazılamadı.";
    }
}

package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.AdminMostSelectedRequest;
import com.carland.carland_service.dto.response.AdminMostSelectedServiceRow;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.AdminMostSelectedService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

/**
 * tr: Admin «Most selected». Filial seçilir, aktiv individual xidmətin switch-i PUT edir.
 * en: Admin "Most selected". Pick a branch. The switch PUTs that branch's active individual service.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminMostSelectedController {

    private static final String ADMIN_URL = "https://digital-innovation.agency";

    private final AdminAccessService adminAccessService;
    private final AdminMostSelectedService adminMostSelectedService;

    @GetMapping(value = "/admin/most-selected", produces = MediaType.TEXT_HTML_VALUE)
    public String page(HttpServletRequest request, Model model) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        model.addAttribute("branches", adminMostSelectedService.branches());
        model.addAttribute("nameAz", MostSelectedNameController.text("az"));
        model.addAttribute("nameEn", MostSelectedNameController.text("en"));
        model.addAttribute("nameRu", MostSelectedNameController.text("ru"));
        return "most-selected";
    }

    @GetMapping("/admin/most-selected/branches/{branchId}/services")
    @ResponseBody
    public ResponseEntity<List<AdminMostSelectedServiceRow>> services(@PathVariable Long branchId,
                                                                      HttpServletRequest request) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(adminMostSelectedService.services(branchId));
    }

    @PutMapping(value = "/admin/most-selected/branches/{branchId}/services/{serviceId}",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<AdminMostSelectedServiceRow> set(@PathVariable Long branchId,
                                                           @PathVariable Long serviceId,
                                                           @RequestBody AdminMostSelectedRequest body,
                                                           HttpServletRequest request) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(adminMostSelectedService.set(branchId, serviceId, body));
    }
}

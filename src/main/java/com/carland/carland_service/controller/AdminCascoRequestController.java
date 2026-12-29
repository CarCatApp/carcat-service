package com.carland.carland_service.controller;

import com.carland.carland_service.entity.CascoRequest;
import com.carland.carland_service.repository.CascoRequestRepository;
import com.carland.carland_service.repository.CascoRequestSpec;
import com.carland.carland_service.security.AdminAccessService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * tr: Admin kasko sorğu siyahısı. Redis yoxdur, cədvəl casco_requests.
 * en: Admin casco request list. No Redis. Table casco_requests.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminCascoRequestController {

    private static final String ADMIN_URL = "https://digital-innovation.agency";
    private static final int PAGE_SIZE = 20;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));

    private final AdminAccessService adminAccessService;
    private final CascoRequestRepository cascoRequestRepository;

    @GetMapping("/admin/casco-requests")
    public String page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String vin,
            @RequestParam(required = false) String status,
            HttpServletRequest request,
            Model model
    ) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        int pageIndex = Math.max(page, 1) - 1;
        Pageable pageable = PageRequest.of(pageIndex, PAGE_SIZE, NEWEST_FIRST);
        Page<CascoRequest> rows = cascoRequestRepository.findAll(
                CascoRequestSpec.filters(phone, vin, status), pageable);
        addPagination(model, rows.getTotalPages(), pageIndex);
        model.addAttribute("rows", rows);
        model.addAttribute("filterPhone", blankToNull(phone));
        model.addAttribute("filterVin", blankToNull(vin));
        model.addAttribute("filterStatus", blankToNull(status));
        return "casco-requests";
    }

    private static String blankToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void addPagination(Model model, int rawTotalPages, int pageIndex) {
        int totalPages = Math.max(rawTotalPages, 1);
        int currentPage = pageIndex + 1;
        int windowStart = Math.max(1, currentPage - 2);
        int windowEnd = Math.min(totalPages, currentPage + 2);
        if (windowStart > windowEnd) {
            windowStart = windowEnd;
        }
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("windowStart", windowStart);
        model.addAttribute("windowEnd", windowEnd);
    }
}

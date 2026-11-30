package com.carland.carland_service.controller;

import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.BookingFeedbackService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * tr: Tamamlanmış rezerv geribildirimleri. Cookie auth.
 * en: Feedback for completed bookings. Cookie auth.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminBookingFeedbackController {

    private static final String ADMIN_URL = "https://digital-innovation.agency";

    private final AdminAccessService adminAccessService;
    private final BookingFeedbackService bookingFeedbackService;

    @GetMapping(value = "/admin/booking-feedback", produces = MediaType.TEXT_HTML_VALUE)
    public String page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String surname,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String vin,
            HttpServletRequest request,
            Model model
    ) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        Page<?> rows = bookingFeedbackService.adminPage(page, branchId, kind, name, surname, phone, vin);
        addPagination(model, rows.getTotalPages(), Math.max(page, 1) - 1);
        model.addAttribute("rows", rows.getContent());
        model.addAttribute("total", rows.getTotalElements());
        model.addAttribute("branches", bookingFeedbackService.adminBranches());
        model.addAttribute("filterBranchId", branchId);
        model.addAttribute("filterKind", blank(kind));
        model.addAttribute("filterName", blank(name));
        model.addAttribute("filterSurname", blank(surname));
        model.addAttribute("filterPhone", blank(phone));
        model.addAttribute("filterVin", blank(vin));
        return "booking-feedback";
    }

    private static void addPagination(Model model, int rawTotalPages, int pageIndex) {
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

    private static String blank(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }
}

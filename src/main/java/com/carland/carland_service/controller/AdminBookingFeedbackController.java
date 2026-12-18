package com.carland.carland_service.controller;

import com.carland.carland_service.dto.booking.AdminBookingFeedbackRow;
import com.carland.carland_service.dto.booking.AdminOpsPage;
import com.carland.carland_service.dto.booking.AdminPartnerBranches;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.AdminBranchCatalogService;
import com.carland.carland_service.service.AdminOpsFilters;
import com.carland.carland_service.service.BookingFeedbackService;
import com.carland.carland_service.util.AdminListPages;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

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
    private final AdminBranchCatalogService catalogService;

    @GetMapping(value = "/admin/booking-feedback", produces = MediaType.TEXT_HTML_VALUE)
    public String page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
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
        List<Long> branches = merge(branchIds, branchId);
        List<Long> partners = AdminOpsFilters.ids(partnerIds);
        Page<?> rows = bookingFeedbackService.adminPage(page, branches, partners, kind, name, surname, phone, vin);
        List<AdminPartnerBranches> catalog = catalogService.grouped();
        List<Long> checked = AdminOpsFilters.checkedBranchIds(catalog, branches, partners);
        model.addAttribute("rows", rows.getContent());
        model.addAttribute("total", rows.getTotalElements());
        model.addAttribute("partners", catalog);
        model.addAttribute("selectedBranchIds", checked);
        model.addAttribute("selectedLabel", AdminOpsFilters.selectedLabel(catalog, checked));
        model.addAttribute("opsActive", "feedback");
        model.addAttribute("filterKind", blank(kind));
        model.addAttribute("filterName", blank(name));
        model.addAttribute("filterSurname", blank(surname));
        model.addAttribute("filterPhone", blank(phone));
        model.addAttribute("filterVin", blank(vin));
        AdminListPages.window(model, rows.getTotalElements(), Math.max(page, 1), "/admin/booking-feedback",
                AdminListPages.filterQuery(request));
        return "booking-feedback";
    }

    @GetMapping(value = "/admin/booking-feedback/data", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> data(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String surname,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String vin,
            HttpServletRequest request
    ) {
        return switch (adminAccessService.inspect(request)) {
            case MISSING, INVALID -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "JWT token required"));
            case FORBIDDEN -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Admin not found"));
            case OK -> {
                Page<AdminBookingFeedbackRow> rows = bookingFeedbackService.adminPage(
                        page, merge(branchIds, branchId), AdminOpsFilters.ids(partnerIds), kind, name, surname, phone, vin);
                yield ResponseEntity.ok(AdminOpsPage.<AdminBookingFeedbackRow>builder()
                        .page(rows.getNumber() + 1)
                        .pageSize(rows.getSize())
                        .total(rows.getTotalElements())
                        .items(rows.getContent())
                        .build());
            }
        };
    }

    private static List<Long> merge(List<Long> branchIds, Long branchId) {
        List<Long> ids = AdminOpsFilters.ids(branchIds);
        if (branchId == null || ids.contains(branchId)) {
            return ids;
        }
        java.util.ArrayList<Long> out = new java.util.ArrayList<>(ids);
        out.add(branchId);
        return List.copyOf(out);
    }

    private static String blank(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }
}

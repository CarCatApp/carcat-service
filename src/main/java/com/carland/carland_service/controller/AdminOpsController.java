package com.carland.carland_service.controller;

import com.carland.carland_service.dto.booking.AdminOpsPage;
import com.carland.carland_service.dto.booking.AdminPartnerBranches;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.AdminBranchCatalogService;
import com.carland.carland_service.service.AdminOpsFilters;
import com.carland.carland_service.service.AdminOpsService;
import com.carland.carland_service.util.AdminListPages;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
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
 * tr: Süper admin listeleri. Partner ve müşteri tokenı giremez. Boş filial = hepsi.
 * en: Super-admin lists. Partner and customer tokens cannot call them. No branch means every branch.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class AdminOpsController {

    private static final String ADMIN_URL = "https://digital-innovation.agency";

    private final AdminAccessService adminAccessService;
    private final AdminBranchCatalogService catalogService;
    private final AdminOpsService adminOpsService;

    @GetMapping(value = "/admin/ops/bookings", produces = MediaType.TEXT_HTML_VALUE)
    public String bookingsPage(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String ref,
            @RequestParam(required = false) String vin,
            @RequestParam(required = false) String plate,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            HttpServletRequest request,
            Model model) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        List<Long> branches = AdminOpsFilters.ids(branchIds);
        List<Long> partners = AdminOpsFilters.ids(partnerIds);
        AdminOpsPage<?> rows = adminOpsService.bookings(page, branches, partners, status, ref, vin, plate,
                firstName, lastName, phone, dateFrom, dateTo);
        fill(model, request, "/admin/ops/bookings", "bookings", rows, branches, partners);
        model.addAttribute("filterStatus", AdminOpsFilters.statusKey(status));
        model.addAttribute("filterRef", AdminOpsFilters.text(ref));
        model.addAttribute("filterVin", AdminOpsFilters.text(vin));
        model.addAttribute("filterPlate", AdminOpsFilters.text(plate));
        model.addAttribute("filterFirstName", AdminOpsFilters.text(firstName));
        model.addAttribute("filterLastName", AdminOpsFilters.text(lastName));
        model.addAttribute("filterPhone", AdminOpsFilters.text(phone));
        model.addAttribute("filterDateFrom", AdminOpsFilters.text(dateFrom));
        model.addAttribute("filterDateTo", AdminOpsFilters.text(dateTo));
        return "ops-bookings";
    }

    @GetMapping(value = "/admin/ops/bookings/data", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> bookingsData(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String ref,
            @RequestParam(required = false) String vin,
            @RequestParam(required = false) String plate,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(adminOpsService.bookings(page, AdminOpsFilters.ids(branchIds), AdminOpsFilters.ids(partnerIds),
                status, ref, vin, plate, firstName, lastName, phone, dateFrom, dateTo));
    }

    @GetMapping(value = "/admin/ops/chat", produces = MediaType.TEXT_HTML_VALUE)
    public String chatPage(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String q,
            HttpServletRequest request,
            Model model) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        List<Long> branches = AdminOpsFilters.ids(branchIds);
        List<Long> partners = AdminOpsFilters.ids(partnerIds);
        fill(model, request, "/admin/ops/chat", "chat", adminOpsService.chat(page, branches, partners, q), branches, partners);
        model.addAttribute("filterQ", AdminOpsFilters.text(q));
        return "ops-chat";
    }

    @GetMapping(value = "/admin/ops/chat/data", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> chatData(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String q,
            HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(adminOpsService.chat(page, AdminOpsFilters.ids(branchIds), AdminOpsFilters.ids(partnerIds), q));
    }

    @GetMapping(value = "/admin/ops/arrivals", produces = MediaType.TEXT_HTML_VALUE)
    public String arrivalsPage(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String day,
            HttpServletRequest request,
            Model model) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        List<Long> branches = AdminOpsFilters.ids(branchIds);
        List<Long> partners = AdminOpsFilters.ids(partnerIds);
        String shown = AdminOpsFilters.dayOrToday(day).toString();
        fill(model, request, "/admin/ops/arrivals", "arrivals",
                adminOpsService.arrivals(page, branches, partners, shown), branches, partners);
        model.addAttribute("filterDay", shown);
        return "ops-arrivals";
    }

    @GetMapping(value = "/admin/ops/arrivals/data", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> arrivalsData(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String day,
            HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(adminOpsService.arrivals(page, AdminOpsFilters.ids(branchIds),
                AdminOpsFilters.ids(partnerIds), day));
    }

    @GetMapping(value = "/admin/ops/slots", produces = MediaType.TEXT_HTML_VALUE)
    public String slotsPage(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String day,
            @RequestParam(required = false) String service,
            HttpServletRequest request,
            Model model) {
        if (!adminAccessService.isPanelAdmin(request)) {
            return "redirect:" + ADMIN_URL + "/admin/";
        }
        List<Long> branches = AdminOpsFilters.ids(branchIds);
        List<Long> partners = AdminOpsFilters.ids(partnerIds);
        String shown = AdminOpsFilters.dayOrToday(day).toString();
        String serviceKey = AdminOpsFilters.serviceKey(service);
        fill(model, request, "/admin/ops/slots", "slots",
                adminOpsService.slots(page, branches, partners, shown, serviceKey), branches, partners);
        model.addAttribute("filterDay", shown);
        model.addAttribute("filterService", serviceKey);
        return "ops-slots";
    }

    @GetMapping(value = "/admin/ops/slots/data", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> slotsData(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) List<Long> branchIds,
            @RequestParam(required = false) List<Long> partnerIds,
            @RequestParam(required = false) String day,
            @RequestParam(required = false) String service,
            HttpServletRequest request) {
        ResponseEntity<?> denied = guard(request);
        if (denied != null) {
            return denied;
        }
        return ResponseEntity.ok(adminOpsService.slots(page, AdminOpsFilters.ids(branchIds),
                AdminOpsFilters.ids(partnerIds), day, service));
    }

    private void fill(Model model, HttpServletRequest request, String path, String active, AdminOpsPage<?> rows,
                      List<Long> branchIds, List<Long> partnerIds) {
        List<AdminPartnerBranches> partners = catalogService.grouped();
        List<Long> checked = AdminOpsFilters.checkedBranchIds(partners, branchIds, partnerIds);
        model.addAttribute("rows", rows.getItems());
        model.addAttribute("total", rows.getTotal());
        model.addAttribute("opsActive", active);
        model.addAttribute("partners", partners);
        model.addAttribute("selectedBranchIds", checked);
        model.addAttribute("selectedLabel", AdminOpsFilters.selectedLabel(partners, checked));
        AdminListPages.window(model, rows.getTotal(), rows.getPage(), path, AdminListPages.filterQuery(request));
    }

    private ResponseEntity<?> guard(HttpServletRequest request) {
        return switch (adminAccessService.inspect(request)) {
            case MISSING, INVALID -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "JWT token required"));
            case FORBIDDEN -> ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Admin not found"));
            case OK -> null;
        };
    }
}

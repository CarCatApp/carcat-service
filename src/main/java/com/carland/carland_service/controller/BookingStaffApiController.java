package com.carland.carland_service.controller;

import com.carland.carland_service.dto.booking.BookingHistoryResponse;
import com.carland.carland_service.dto.booking.BookingInboxResponse;
import com.carland.carland_service.dto.booking.BookingStaffOrgResponse;
import com.carland.carland_service.dto.booking.StaffNotesResponse;
import com.carland.carland_service.dto.booking.StaffCompletionDraftView;
import com.carland.carland_service.dto.request.StaffCompleteRequest;
import com.carland.carland_service.dto.booking.BookingRejectRequest;
import com.carland.carland_service.dto.booking.BookingView;
import com.carland.carland_service.dto.booking.StaffBookingFeedbackPage;
import com.carland.carland_service.dto.booking.StaffBookingFeedbackResponse;
import com.carland.carland_service.dto.booking.StaffAuditRequest;
import com.carland.carland_service.dto.booking.StaffLoginGateResponse;
import com.carland.carland_service.enums.BookingStaffRole;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.security.BookingStaffRequestAuth;
import com.carland.carland_service.security.InternalTokenValidator;
import com.carland.carland_service.security.WebhookAuthFailure;
import com.carland.carland_service.security.WebhookAuthValidationResult;
import com.carland.carland_service.service.BookingOrgService;
import com.carland.carland_service.service.BookingStaffAccess;
import com.carland.carland_service.service.BookingStaffAuditService;
import com.carland.carland_service.service.StaffBookingLiveService;
import com.carland.carland_service.service.StaffBookingService;
import com.carland.carland_service.entity.BookingStaff;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class BookingStaffApiController {

    private final BookingOrgService bookingOrgService;
    private final BookingStaffAuditService staffAuditService;
    private final BookingStaffRequestAuth bookingStaffRequestAuth;
    private final InternalTokenValidator internalTokenValidator;
    private final StaffBookingService staffBookingService;
    private final StaffBookingLiveService staffBookingLiveService;
    private final BookingStaffAccess bookingStaffAccess;

    @GetMapping("/api/v1/booking/staff/branches")
    public BookingStaffOrgResponse myBranches(
            HttpServletRequest request,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        Long userId = bookingStaffRequestAuth.userId(request);
        boolean mustChange = bookingStaffRequestAuth.mustChangePassword(request);
        return bookingOrgService.visiblePartner(userId, mustChange, acceptLanguage);
    }

    @GetMapping(value = "/api/v1/booking/staff/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter live(
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestParam Long branchId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        bookingStaffAccess.requireWritableBranch(
                bookingStaffAccess.requireStaff(
                        bookingStaffRequestAuth.userId(request),
                        bookingStaffRequestAuth.mustChangePassword(request),
                        acceptLanguage),
                branchId,
                acceptLanguage);
        response.setHeader("Cache-Control", "no-cache, no-store, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Content-Encoding", "identity");
        return staffBookingLiveService.listen(branchId);
    }

    @GetMapping(value = "/api/v1/booking/staff/live/head", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter liveHead(
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        BookingStaff staff = bookingStaffAccess.requireStaff(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                acceptLanguage);
        if (!BookingStaffRole.HEAD_ADMIN.name().equals(staff.getRole())) {
            throw new ForbiddenException("Head admin only");
        }
        response.setHeader("Cache-Control", "no-cache, no-store, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Content-Encoding", "identity");
        return staffBookingLiveService.listenHead();
    }

    @GetMapping(value = "/api/v1/booking/staff/live/partner", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter livePartner(
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        BookingStaff staff = bookingStaffAccess.requireStaff(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                acceptLanguage);
        if (!BookingStaffRole.PARTNER_ADMIN.name().equals(staff.getRole())
                || staff.getPartner() == null
                || staff.getPartner().getId() == null) {
            throw new ForbiddenException("Partner admin only");
        }
        response.setHeader("Cache-Control", "no-cache, no-store, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Content-Encoding", "identity");
        return staffBookingLiveService.listenPartner(staff.getPartner().getId());
    }

    @GetMapping("/api/v1/booking/staff/bookings")
    public BookingInboxResponse inbox(
            HttpServletRequest request,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String vin,
            @RequestParam(required = false) String plate,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo
    ) {
        return staffBookingService.inbox(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                status, branchId, page, pageSize, timezone, acceptLanguage,
                vin, plate, firstName, lastName, phone, dateFrom, dateTo);
    }

    @GetMapping("/api/v1/booking/staff/bookings/{bookingId}/history")
    public BookingHistoryResponse history(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return staffBookingService.history(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/accept")
    public BookingView accept(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone
    ) {
        return staffBookingService.accept(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, timezone, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/reject")
    public BookingView reject(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestBody(required = false) BookingRejectRequest body
    ) {
        return staffBookingService.reject(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, body, timezone, acceptLanguage);
    }

    @GetMapping("/api/v1/booking/staff/notes")
    public StaffNotesResponse notes(
            HttpServletRequest request,
            @RequestParam String kind,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return staffBookingService.notes(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                kind, acceptLanguage);
    }

    /**
     * tr: "Xidməti tamamla" pəncərəsinin taslağı: kartlar, fərdi xidmət siyahısı, məhsullar (AZN).
     * en: Draft for the "Complete service" dialog: cards, individual-service list, products (AZN).
     */
    @GetMapping("/api/v1/booking/staff/bookings/{bookingId}/completion-draft")
    public StaffCompletionDraftView completionDraft(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return staffBookingService.completionDraft(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, acceptLanguage);
    }

    /**
     * tr: Rəy siyahısı. Head admin branchId olmadan bütün filiallar, onunla seçilmiş filial.
     *     Tək filial istifadəçisi yalnız öz filialı.
     * en: Feedback list. Head admin without branchId is every branch, with it the selected branch.
     *     A single-branch user sees only their branch.
     */
    @GetMapping("/api/v1/booking/staff/feedbacks")
    public StaffBookingFeedbackPage feedbacks(
            HttpServletRequest request,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) String branchIds,
            @RequestParam(defaultValue = "1") int page,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return staffBookingService.feedbackPage(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                branchId,
                branchIds,
                page,
                acceptLanguage);
    }

    /**
     * tr: Gövdə olmadan yalnız status dəyişir. detailed şöbədə gövdə rəqəmsal tarixçəyə yazılır.
     * en: Without a body only the status changes. On a detailed branch the body is written to the digital history.
     */
    @GetMapping("/api/v1/booking/staff/bookings/{bookingId}/feedback")
    public StaffBookingFeedbackResponse feedback(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return staffBookingService.feedback(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId,
                acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/processing")
    public BookingView startProcessing(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone
    ) {
        return staffBookingService.startProcessing(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, timezone, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/ready")
    public BookingView returnToReady(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone
    ) {
        return staffBookingService.returnToReady(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, timezone, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/complete")
    public BookingView complete(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestBody(required = false) StaffCompleteRequest body
    ) {
        return staffBookingService.complete(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, body, timezone, acceptLanguage);
    }

    /**
     * tr: İcra edilir növbəni imtina edir. Səbəb məcburidir.
     * en: Declines a processing booking. A reason is required.
     */
    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/refuse")
    public BookingView refuse(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestBody(required = false) BookingRejectRequest body
    ) {
        return staffBookingService.refuse(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, body, timezone, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/no-show")
    public BookingView noShow(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestBody(required = false) BookingRejectRequest body
    ) {
        return staffBookingService.noShow(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, body, timezone, acceptLanguage);
    }

    /**
     * tr: Partner siyahısından gizlədir. Status dəyişmir.
     * en: Hides the booking from the partner list. Status stays the same.
     */
    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/hide")
    public BookingView hide(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone
    ) {
        return staffBookingService.hide(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, timezone, acceptLanguage);
    }

    /**
     * tr: Gizlədilmiş sətri siyahıya qaytarır. Status dəyişmir.
     * en: Restores a hidden booking to the list. Status stays the same.
     */
    @PostMapping("/api/v1/booking/staff/bookings/{bookingId}/unhide")
    public BookingView unhide(
            HttpServletRequest request,
            @PathVariable Long bookingId,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone
    ) {
        return staffBookingService.unhide(
                bookingStaffRequestAuth.userId(request),
                bookingStaffRequestAuth.mustChangePassword(request),
                bookingId, timezone, acceptLanguage);
    }

    @GetMapping("/api/v1/internal/booking/staff/login-gate")
    public ResponseEntity<?> loginGate(@RequestParam Long userId, HttpServletRequest request) {
        WebhookAuthValidationResult result = internalTokenValidator.validate(request);
        if (!result.isValid()) {
            HttpStatus status = result.getFailure() == WebhookAuthFailure.INTERNAL_TOKEN_NOT_CONFIGURED
                    ? HttpStatus.SERVICE_UNAVAILABLE
                    : HttpStatus.UNAUTHORIZED;
            return ResponseEntity.status(status).body(Map.of("error", result.getFailure().name()));
        }
        StaffLoginGateResponse gate = bookingOrgService.loginGate(userId);
        return ResponseEntity.ok(gate);
    }

    @PostMapping("/api/v1/internal/booking/staff/activate")
    public ResponseEntity<?> activate(@RequestParam Long userId, HttpServletRequest request) {
        WebhookAuthValidationResult result = internalTokenValidator.validate(request);
        if (!result.isValid()) {
            HttpStatus status = result.getFailure() == WebhookAuthFailure.INTERNAL_TOKEN_NOT_CONFIGURED
                    ? HttpStatus.SERVICE_UNAVAILABLE
                    : HttpStatus.UNAUTHORIZED;
            return ResponseEntity.status(status).body(Map.of("error", result.getFailure().name()));
        }
        bookingOrgService.activateStaff(userId);
        return ResponseEntity.ok(Map.of("status", "ACTIVE"));
    }

    @PostMapping("/api/v1/internal/booking/staff/audit")
    public ResponseEntity<?> audit(@RequestBody StaffAuditRequest body, HttpServletRequest request) {
        WebhookAuthValidationResult result = internalTokenValidator.validate(request);
        if (!result.isValid()) {
            HttpStatus status = result.getFailure() == WebhookAuthFailure.INTERNAL_TOKEN_NOT_CONFIGURED
                    ? HttpStatus.SERVICE_UNAVAILABLE
                    : HttpStatus.UNAUTHORIZED;
            return ResponseEntity.status(status).body(Map.of("error", result.getFailure().name()));
        }
        staffAuditService.record(body);
        return ResponseEntity.ok(Map.of("status", "RECORDED"));
    }
}

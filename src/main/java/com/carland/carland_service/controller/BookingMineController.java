package com.carland.carland_service.controller;

import com.carland.carland_service.dto.booking.BookingCancelReasonsResponse;
import com.carland.carland_service.dto.booking.BookingCancelRequest;
import com.carland.carland_service.dto.booking.BookingDetailResponse;
import com.carland.carland_service.dto.booking.BookingFeedbackResponse;
import com.carland.carland_service.dto.booking.BookingFeedbackSubmitRequest;
import com.carland.carland_service.dto.booking.BookingMineResponse;
import com.carland.carland_service.dto.booking.BookingPatchRequest;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.service.BookingFeedbackService;
import com.carland.carland_service.service.BookingMineService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * tr: Owner rezervasyon listesi + detay + iptal (CRCT-285). Flag: booking.
 * purpose boş veya recently: her şubenin son rezervasyonu. all: bütün kayıtlar, en yeni önce.
 * en: Owner booking list + detail + cancel (CRCT-285). Flag: booking.
 * purpose blank or recently: latest booking per branch. all: every booking, newest first.
 */
@RestController
@RequiredArgsConstructor
public class BookingMineController {

    private final BookingMineService bookingMineService;
    private final BookingFeedbackService bookingFeedbackService;

    @GetMapping({"/api/v1/booking/bookings", "/api/v1/booking/bookings/mine"})
    public BookingMineResponse mine(
            @RequestHeader("Authorization") String token,
            @RequestHeader("X-User-Id") String userIdHeader,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long carId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String purpose
    ) {
        return bookingMineService.mine(
                parseUserId(userIdHeader), status, carId, page, pageSize, limit, timezone, acceptLanguage, purpose);
    }

    @GetMapping({"/api/v1/booking/cancel-reasons", "/api/v1/booking/bookings/cancel-reasons"})
    public BookingCancelReasonsResponse cancelReasons(
            @RequestHeader("Authorization") String token,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage
    ) {
        return bookingMineService.cancelReasons(acceptLanguage);
    }

    @GetMapping("/api/v1/booking/bookings/{bookingId}")
    public BookingDetailResponse detail(
            @RequestHeader("Authorization") String token,
            @RequestHeader("X-User-Id") String userIdHeader,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @PathVariable String bookingId
    ) {
        return bookingMineService.detail(parseUserId(userIdHeader), bookingId, timezone, acceptLanguage);
    }

    @PatchMapping("/api/v1/booking/bookings/{bookingId}")
    public BookingDetailResponse patch(
            @RequestHeader("Authorization") String token,
            @RequestHeader("X-User-Id") String userIdHeader,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @PathVariable String bookingId,
            @RequestBody(required = false) BookingPatchRequest request
    ) {
        return bookingMineService.patch(parseUserId(userIdHeader), bookingId, request, timezone, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/cancel")
    public BookingDetailResponse cancel(
            @RequestHeader("Authorization") String token,
            @RequestHeader("X-User-Id") String userIdHeader,
            @RequestHeader(value = "X-Client-Timezone", required = false) String timezone,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @PathVariable String bookingId,
            @RequestBody(required = false) BookingCancelRequest request
    ) {
        return bookingMineService.cancel(parseUserId(userIdHeader), bookingId, request, timezone, acceptLanguage);
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/feedback/seen")
    public BookingFeedbackResponse feedbackSeen(
            @RequestHeader("Authorization") String token,
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId
    ) {
        return bookingFeedbackService.seen(parseUserId(userIdHeader), bookingId);
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/feedback/reject")
    public BookingFeedbackResponse feedbackReject(
            @RequestHeader("Authorization") String token,
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId
    ) {
        return bookingFeedbackService.reject(parseUserId(userIdHeader), bookingId);
    }

    @PostMapping("/api/v1/booking/bookings/{bookingId}/feedback/submit")
    public BookingFeedbackResponse feedbackSubmit(
            @RequestHeader("Authorization") String token,
            @RequestHeader("X-User-Id") String userIdHeader,
            @PathVariable String bookingId,
            @RequestBody(required = false) BookingFeedbackSubmitRequest request
    ) {
        return bookingFeedbackService.submit(parseUserId(userIdHeader), bookingId, request);
    }

    private static Long parseUserId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw MissingFieldException.required("X-User-Id");
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            throw MissingFieldException.required("X-User-Id");
        }
    }
}

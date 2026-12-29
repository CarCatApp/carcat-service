package com.carland.carland_service.controller;

import com.carland.carland_service.dto.booking.BookingDetailResponse;
import com.carland.carland_service.dto.booking.BookingFeedbackResponse;
import com.carland.carland_service.dto.booking.BookingFeedbackSubmitRequest;
import com.carland.carland_service.dto.booking.BookingMineResponse;
import com.carland.carland_service.service.BusinessBookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/business")
@RequiredArgsConstructor
public class BusinessBookingController {

    private final BusinessBookingService businessBookingService;

    @GetMapping("/bookings")
    public BookingMineResponse list(
            @RequestHeader("phoneNumber") String phoneNumber,
            @RequestHeader("X-Business-User-Id") String businessUserId,
            @RequestHeader("Accept-Language") String acceptLanguage,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return businessBookingService.list(phoneNumber, businessUserId, acceptLanguage, status, page, pageSize);
    }

    @GetMapping("/car/{carId}/bookings")
    public BookingMineResponse listForCar(
            @PathVariable Long carId,
            @RequestHeader("phoneNumber") String phoneNumber,
            @RequestHeader("X-Business-User-Id") String businessUserId,
            @RequestHeader("Accept-Language") String acceptLanguage,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return businessBookingService.listForCar(
                carId, phoneNumber, businessUserId, acceptLanguage, status, page, pageSize);
    }

    @GetMapping("/bookings/{bookingId}")
    public BookingDetailResponse detail(
            @PathVariable String bookingId,
            @RequestHeader("phoneNumber") String phoneNumber,
            @RequestHeader("X-Business-User-Id") String businessUserId,
            @RequestHeader("Accept-Language") String acceptLanguage) {
        return businessBookingService.detail(bookingId, phoneNumber, businessUserId, acceptLanguage);
    }

    @PostMapping("/bookings/{bookingId}/feedback/submit")
    public BookingFeedbackResponse submitFeedback(
            @PathVariable String bookingId,
            @RequestHeader("phoneNumber") String phoneNumber,
            @RequestHeader("X-Business-User-Id") String businessUserId,
            @RequestHeader("Accept-Language") String acceptLanguage,
            @RequestBody(required = false) BookingFeedbackSubmitRequest request) {
        return businessBookingService.submitFeedback(
                bookingId, phoneNumber, businessUserId, acceptLanguage, request);
    }
}

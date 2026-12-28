package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.StaffBookingArrival;
import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.DeviceToken;
import com.carland.carland_service.enums.BookingStaffStatus;
import com.carland.carland_service.repository.BookingStaffRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * tr: Yeni rezervasyon commit olunca şube staff token'larına {@code carcat-partner} FCM gönderir.
 *     Token {@code booking.customerUserId} ile değil, staff {@code userId} ile seçilir. Hata SSE ve maili geri almaz.
 * en: After a new booking commits, sends {@code carcat-partner} FCM to that branch staff tokens.
 *     The token is chosen by staff {@code userId}, not {@code booking.customerUserId}. A failure does not undo SSE or mail.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StaffBookingPushService {

    static final String TITLE = "Yeni rezervasiya";

    private final BookingStaffRepository staffRepository;
    private final BranchRepository branchRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final PushNotificationService pushNotificationService;

    @Transactional(readOnly = true)
    public void sendNewBooking(StaffBookingArrival arrival) {
        if (arrival == null || arrival.getBookingId() == null || arrival.getBranchId() == null) {
            return;
        }
        try {
            deliver(arrival);
        } catch (Exception ex) {
            log.warn("staff booking push skipped bookingId={} branchId={} error={}",
                    arrival.getBookingId(), arrival.getBranchId(), ex.getClass().getSimpleName());
        }
    }

    private void deliver(StaffBookingArrival arrival) {
        Long partnerId = partnerIdOf(arrival.getBranchId());
        List<BookingStaff> rows = staffRepository.findArrivalRecipients(
                arrival.getBranchId(), partnerId == null ? -1L : partnerId);
        Set<Long> userIds = new LinkedHashSet<>();
        for (BookingStaff row : rows) {
            if (row == null || row.getUserId() == null) {
                continue;
            }
            if (!BookingStaffStatus.ACTIVE.name().equals(row.getStatus())) {
                continue;
            }
            if (!StaffCooperation.placeOpen(row)) {
                continue;
            }
            userIds.add(row.getUserId());
        }
        if (userIds.isEmpty()) {
            log.info("staff booking push skipped, no staff bookingId={} branchId={}",
                    arrival.getBookingId(), arrival.getBranchId());
            return;
        }
        String title = TITLE;
        String body = bodyOf(arrival);
        Map<String, String> data = dataOf(arrival);
        for (Long userId : userIds) {
            sendOne(arrival, userId, title, body, data);
        }
    }

    private void sendOne(
            StaffBookingArrival arrival, Long userId, String title, String body, Map<String, String> data) {
        try {
            DeviceToken row = deviceTokenRepository.findByUserId(userId);
            if (row == null || row.getDeviceToken() == null || row.getDeviceToken().isBlank()) {
                log.info("staff booking push skipped, no device token userId={} bookingId={} ref={}",
                        userId, arrival.getBookingId(), arrival.getRef());
                return;
            }
            String response = pushNotificationService.sendPartner(
                    title, body, row.getDeviceToken().trim(), data);
            log.info("staff booking push sent userId={} bookingId={} ref={} response={}",
                    userId, arrival.getBookingId(), arrival.getRef(), response);
        } catch (Exception ex) {
            log.warn("staff booking push failed userId={} bookingId={} ref={} error={}",
                    userId, arrival.getBookingId(), arrival.getRef(), ex.getClass().getSimpleName());
        }
    }

    private Long partnerIdOf(Long branchId) {
        return branchRepository.findByIdWithPartner(branchId)
                .map(Branch::getPartner)
                .map(partner -> partner == null ? null : partner.getId())
                .orElse(null);
    }

    static String bodyOf(StaffBookingArrival arrival) {
        String branch = text(arrival.getBranchName());
        String ref = text(arrival.getRef());
        String day = text(arrival.getDay());
        String start = text(arrival.getStart());
        StringBuilder body = new StringBuilder();
        if (!branch.isEmpty()) {
            body.append(branch);
        }
        if (!ref.isEmpty()) {
            if (!body.isEmpty()) {
                body.append(": ");
            }
            body.append(ref);
        }
        if (!day.isEmpty() || !start.isEmpty()) {
            if (!body.isEmpty()) {
                body.append(". ");
            }
            if (!day.isEmpty()) {
                body.append(day);
            }
            if (!day.isEmpty() && !start.isEmpty()) {
                body.append(", ");
            }
            if (!start.isEmpty()) {
                body.append(start);
            }
        }
        if (body.isEmpty()) {
            return "Yeni rezervasiya gəldi.";
        }
        return body.toString();
    }

    static Map<String, String> dataOf(StaffBookingArrival arrival) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("bookingId", Long.toString(arrival.getBookingId()));
        if (arrival.getBranchId() != null) {
            data.put("branchId", Long.toString(arrival.getBranchId()));
        }
        return data;
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }
}

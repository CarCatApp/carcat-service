package com.carland.carland_service.service;

import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * tr: Yeri yalnız qəbul edilmiş rezervasiya tutur. Yer dolunca gözləyənlər rədd olunur.
 * en: Only an accepted booking takes a place. Waiting requests are rejected once the places are full.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BookingCapacityService {

    public static final String PLACES_FULL = BookingSystemNotes.PLACES_FULL;

    private final BookingRepository bookingRepository;
    private final BookingPushService bookingPushService;
    private final BookingAuditService bookingAuditService;

    /**
     * tr: Qəbul sayı yerə çatıbsa yeni qəbul olmaz.
     * en: A new acceptance is refused once accepted bookings fill the range.
     */
    public void requirePlace(Range range, String acceptLanguage) {
        if (accepted(range) >= capacity(range)) {
            throw new ConflictException(note(acceptLanguage));
        }
    }

    /**
     * tr: Qəbul sayı yerə çatıbsa eyni range-dəki gözləyənləri rədd edir.
     * en: Rejects the other waiting bookings on this range once accepted bookings fill it.
     */
    public void closePendingWhenFull(Range range) {
        if (range == null || range.getRangeId() == null || accepted(range) < capacity(range)) {
            return;
        }
        List<Booking> waiting = bookingRepository.findByRange_RangeIdAndStatus(
                range.getRangeId(), BookingStatus.PENDING.apiValue());
        if (waiting == null) {
            return;
        }
        for (Booking row : waiting) {
            row.setStatus(BookingStatus.REJECTED.apiValue());
            row.stampRejected(OffsetDateTime.now());
            row.setCancelReasonCode(PLACES_FULL);
            row.setCancelNote(note("az"));
            bookingAuditService.recordStatus(row, BookingStatus.PENDING.apiValue(), row.getStatus(),
                    com.carland.carland_service.dto.booking.BookingActor.system(), row.getCancelNote());
            notifyRejected(row);
        }
    }

    /**
     * tr: Push xətası yer dolunca yazılan rəddi geri almır.
     * en: A push failure does not undo the rejection written when the range is full.
     */
    private void notifyRejected(Booking row) {
        try {
            bookingPushService.rejected(row);
        } catch (Exception ex) {
            log.warn("booking full-slot push skipped id={}", row == null ? null : row.getId());
        }
    }

    public static String note(String acceptLanguage) {
        return BookingSystemNotes.text(PLACES_FULL, acceptLanguage);
    }

    private long accepted(Range range) {
        if (range == null || range.getRangeId() == null) {
            return 0;
        }
        return bookingRepository.countByRange_RangeIdAndStatusIn(
                range.getRangeId(), BookingStatus.occupyingCapacity());
    }

    private static int capacity(Range range) {
        if (range == null || range.getWorkerCount() == null) {
            return 0;
        }
        return range.getWorkerCount();
    }
}

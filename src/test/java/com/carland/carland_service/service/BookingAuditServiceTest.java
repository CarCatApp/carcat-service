package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingTimelineItem;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingStatusHistory;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.repository.BookingChangeLogRepository;
import com.carland.carland_service.repository.BookingStatusHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
class BookingAuditServiceTest {

    @Mock BookingStatusHistoryRepository historyRepository;
    @Mock BookingChangeLogRepository changeLogRepository;

    BookingAuditService service;
    Booking booking;
    Range range;

    @BeforeEach
    void setUp() {
        service = new BookingAuditService(historyRepository, changeLogRepository);
        range = Range.builder()
                .rangeId(10L)
                .start(OffsetDateTime.parse("2026-12-21T06:00:00Z"))
                .bookingMode("approval")
                .build();
        booking = Booking.builder()
                .id(1L)
                .status("completed")
                .range(range)
                .createdAt(OffsetDateTime.parse("2026-12-20T09:53:00Z"))
                .acceptedTime(OffsetDateTime.parse("2026-12-20T11:28:00Z"))
                .completedTime(OffsetDateTime.parse("2026-12-21T07:20:00Z"))
                .build();
    }

    @Test
    void historyRowsKeepAcceptanceLateStartAndExecution() {
        List<BookingStatusHistory> rows = List.of(
                row(null, "pending", "2026-12-20T09:53:00Z"),
                row("pending", "confirmed", "2026-12-20T11:28:00Z"),
                row("confirmed", "processing", "2026-12-21T06:05:00Z"),
                row("processing", "completed", "2026-12-21T07:20:00Z")
        );

        List<BookingTimelineItem> timeline = service.buildTimeline(booking, rows);

        assertEquals("created", timeline.get(0).getStatus());
        assertEquals("confirmed", timeline.get(1).getStatus());
        assertEquals(95, timeline.get(1).getDurationMinutes());
        assertEquals("processing", timeline.get(2).getStatus());
        assertEquals(5, timeline.get(2).getDurationMinutes());
        assertEquals("completed", timeline.get(3).getStatus());
        assertEquals(75, timeline.get(3).getDurationMinutes());
    }

    @Test
    void earlyStartIsNegative() {
        booking.setStatus("processing");
        List<BookingStatusHistory> rows = List.of(
                row(null, "pending", "2026-12-20T09:53:00Z"),
                row("pending", "confirmed", "2026-12-20T11:28:00Z"),
                row("confirmed", "processing", "2026-12-21T05:50:00Z")
        );

        List<BookingTimelineItem> timeline = service.buildTimeline(booking, rows);

        assertEquals(-10, timeline.get(2).getDurationMinutes());
        assertTrue(Boolean.TRUE.equals(timeline.get(2).getLive()));
    }

    @Test
    void rollbackAddsANewReadyLineWithoutRewritingTheOldOne() {
        booking.setStatus("confirmed");
        List<BookingStatusHistory> rows = List.of(
                row(null, "pending", "2026-12-20T09:53:00Z"),
                row("pending", "confirmed", "2026-12-20T11:28:00Z"),
                row("confirmed", "processing", "2026-12-21T06:05:00Z"),
                row("processing", "confirmed", "2026-12-21T06:20:00Z")
        );

        List<BookingTimelineItem> timeline = service.buildTimeline(booking, rows);

        assertEquals(4, timeline.size());
        assertEquals("processing", timeline.get(2).getStatus());
        assertEquals("confirmed", timeline.get(3).getStatus());
        assertNull(timeline.get(3).getDurationMinutes());
    }

    @Test
    void legacyCompletedWithoutProcessingTimeLeavesADash() {
        List<BookingTimelineItem> timeline = service.buildTimeline(booking, List.of());

        BookingTimelineItem processing = timeline.stream()
                .filter(item -> "processing".equals(item.getStatus()))
                .findFirst()
                .orElseThrow();
        assertNull(processing.getAt());
        BookingTimelineItem completed = timeline.get(timeline.size() - 1);
        assertEquals("completed", completed.getStatus());
        assertNull(completed.getDurationMinutes());
    }

    private static BookingStatusHistory row(String from, String to, String at) {
        return BookingStatusHistory.builder()
                .fromStatus(from)
                .toStatus(to)
                .changedAt(OffsetDateTime.parse(at))
                .changedByRole("service")
                .build();
    }
}

package com.carland.carland_service.hyperreport;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HyperWebhookReportPlanTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    private static final LocalDate LAST_WEEK = LocalDate.of(2026, 12, 6);

    @Test
    void plateFormatsAndAWeekOldVisitDoesNotCloseToday() {
        HyperWebhookReportPlan.BookingIn today = booking(1, "77-QH-112", time(18, 40), TODAY);
        HyperWebhookReportPlan.WebhookIn stale = webhook(9, "77qh112", time(18, 50), LAST_WEEK, new BigDecimal("40.00"));

        HyperWebhookReportPlan.Result result = HyperWebhookReportPlan.match(List.of(today), List.of(stale));

        assertEquals(1, result.missing());
        assertEquals(0, result.arrived());
        assertEquals(HyperWebhookReportPlan.Mark.MISSING, result.bookings().get(0).mark());
        assertEquals(1, result.orphans().size());
        assertEquals(9L, result.orphans().get(0).id());
    }

    @Test
    void sameDayPlateClosesOnlyTheEarliestBooking() {
        HyperWebhookReportPlan.BookingIn first = booking(1, "10 HZ 090", time(14, 45), TODAY);
        HyperWebhookReportPlan.BookingIn second = booking(2, "10-hz-090", time(16, 10), TODAY);
        HyperWebhookReportPlan.WebhookIn hook = webhook(3, "10hz090", time(14, 52), TODAY, new BigDecimal("152.07"));

        HyperWebhookReportPlan.Result result = HyperWebhookReportPlan.match(List.of(second, first), List.of(hook));

        assertEquals(1, result.arrived());
        assertEquals(1, result.missing());
        assertTrue(result.orphans().isEmpty());
        assertEquals(HyperWebhookReportPlan.Mark.MISSING, result.bookings().get(0).mark());
        assertEquals(HyperWebhookReportPlan.Mark.ARRIVED, result.bookings().get(1).mark());
        assertEquals("CC-2", result.bookings().get(0).ref());
        assertEquals(new BigDecimal("152.07"), result.bookings().get(1).amount());
    }

    @Test
    void blankPlateIsUncheckedAndStaysOutOfTheMissingCount() {
        HyperWebhookReportPlan.BookingIn blank = booking(4, "  ", time(11, 0), TODAY);

        HyperWebhookReportPlan.Result result = HyperWebhookReportPlan.match(List.of(blank), List.of());

        assertEquals(0, result.missing());
        assertEquals(0, result.arrived());
        assertEquals(HyperWebhookReportPlan.Mark.UNCHECKED, result.bookings().get(0).mark());
    }

    @Test
    void windowClosesAt2200() {
        ZoneId baku = ZoneId.of("Asia/Baku");
        HyperWebhookReportPlan.Window window = HyperWebhookReportPlan.window(
                ZonedDateTime.of(2026, 12, 13, 22, 2, 0, 0, baku));

        assertEquals(LocalDate.of(2026, 12, 13), window.reportDay());
        assertEquals(ZonedDateTime.of(2026, 12, 12, 21, 58, 0, 0, baku), window.start());
        assertEquals(ZonedDateTime.of(2026, 12, 13, 21, 58, 0, 0, baku), window.end());
        assertTrue(time(21, 57).atZone(baku).toInstant().isBefore(window.end().toInstant()));
        assertTrue(!time(21, 58).atZone(baku).toInstant().isBefore(window.end().toInstant()));
    }

    private static HyperWebhookReportPlan.BookingIn booking(long id, String plate, LocalDateTime at, LocalDate day) {
        return new HyperWebhookReportPlan.BookingIn(id, plate, "VIN" + id, "Babək", "CC-" + id, at, day);
    }

    private static HyperWebhookReportPlan.WebhookIn webhook(
            long id, String plate, LocalDateTime at, LocalDate day, BigDecimal amount) {
        return new HyperWebhookReportPlan.WebhookIn(id, plate, "VIN" + id, "Babək", at, day, amount);
    }

    private static LocalDateTime time(int hour, int minute) {
        return LocalDateTime.of(2026, 12, 13, hour, minute);
    }
}

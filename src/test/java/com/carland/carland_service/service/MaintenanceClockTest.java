package com.carland.carland_service.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MaintenanceClockTest {

    @Test
    void bakuClockIs24HourWithOffset() {
        OffsetDateTime end = MaintenanceClock.baku("2026-12-03", "23:00");

        assertEquals("2026-12-03T23:00:00+04:00", MaintenanceClock.iso(end));
        assertEquals("2026-12-03", MaintenanceClock.date(end));
        assertEquals("23:00", MaintenanceClock.clock(end));
    }

    @Test
    void retryAfterIsRemainingSecondsOr300() {
        OffsetDateTime end = MaintenanceClock.baku("2026-12-03", "23:00");

        assertEquals(300, MaintenanceClock.retryAfter(null, Instant.parse("2026-12-03T00:00:00Z")));
        assertEquals(90, MaintenanceClock.retryAfter(end, end.toInstant().minusSeconds(90)));
        assertEquals(300, MaintenanceClock.retryAfter(end, end.toInstant().plusSeconds(5)));
    }

    @Test
    void languageIsEnglishOrAzeri() {
        assertEquals("en", MaintenanceClock.language("en-US,en;q=0.9"));
        assertEquals("az", MaintenanceClock.language("ru"));
        assertEquals("az", MaintenanceClock.language(null));
        assertEquals("az", MaintenanceClock.language("az-AZ"));
    }

    @Test
    void rejectsTwelveHourAndBadDay() {
        assertThrows(IllegalArgumentException.class, () -> MaintenanceClock.baku("2026-12-03", "23:60"));
        assertThrows(IllegalArgumentException.class, () -> MaintenanceClock.baku("2026-02-31", "10:00"));
        assertThrows(IllegalArgumentException.class, () -> MaintenanceClock.parse("tomorrow"));
    }
}

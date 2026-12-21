package com.carland.carland_service.reminder;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReminderNoticePlanTest {

    @Test
    void tenPercentBandSendsSoon() {
        assertEquals(ReminderNoticePlan.Action.SOON,
                ReminderNoticePlan.maintenance(8, 10, 0, true, true));
    }

    @Test
    void zeroStaysQuietWhenDueIsOff() {
        assertEquals(ReminderNoticePlan.Action.NONE,
                ReminderNoticePlan.maintenance(0, 13, 0, true, false));
    }

    @Test
    void emptyNextKmDoesNotTurnADateBarIntoZero() {
        assertEquals(5, ReminderNoticePlan.shown(
                250000, 0, 259020L,
                LocalDate.of(2025, 1, 16), LocalDate.of(2027, 1, 16),
                LocalDate.of(2026, 12, 14)));
    }

    @Test
    void aRealZeroKmBeatsADateStillAroundTen() {
        assertEquals(0, ReminderNoticePlan.shown(
                30320, 90320, 259020L,
                LocalDate.of(2026, 3, 14), LocalDate.of(2027, 1, 13),
                LocalDate.of(2026, 12, 14)));
    }

    @Test
    void zeroSendsOnlyDue() {
        assertEquals(ReminderNoticePlan.Action.DUE,
                ReminderNoticePlan.maintenance(0, 10, 0, true, true));
    }

    @Test
    void aboveTheBandSendsNothing() {
        assertEquals(ReminderNoticePlan.Action.NONE,
                ReminderNoticePlan.maintenance(40, 10, 0, true, true));
    }

    @Test
    void mileageSendsOncePerPeriodUntilTheDriverWritesAgain() {
        LocalDateTime wrote = LocalDateTime.of(2026, 1, 1, 10, 0);
        int days = 34;
        assertEquals(0, ReminderNoticePlan.mileagePeriod(wrote, wrote.plusDays(33), days));
        assertEquals(1, ReminderNoticePlan.mileagePeriod(wrote, wrote.plusDays(34), days));
        assertEquals(1, ReminderNoticePlan.mileagePeriod(wrote, wrote.plusDays(67), days));
        assertEquals(2, ReminderNoticePlan.mileagePeriod(wrote, wrote.plusDays(68), days));
        LocalDateTime wroteAgain = wrote.plusDays(40);
        assertEquals(0, ReminderNoticePlan.mileagePeriod(wroteAgain, wroteAgain.plusDays(10), days));
        assertEquals(1, ReminderNoticePlan.mileagePeriod(wroteAgain, wroteAgain.plusDays(34), days));
    }

    @Test
    void createdPercentageDoesNotSendMaintenancePush() {
        assertFalse(ReminderNoticePlan.maintenanceAllowed("CREATED"));
        assertFalse(ReminderNoticePlan.maintenanceAllowed(null));
        assertFalse(ReminderNoticePlan.maintenanceAllowed(""));
        assertFalse(ReminderNoticePlan.maintenanceAllowed("DEACTIVATED"));
        assertTrue(ReminderNoticePlan.maintenanceAllowed("EDITED_BY_CUSTOMER"));
        assertTrue(ReminderNoticePlan.maintenanceAllowed("EDITED_BY_PARTNER"));
        assertTrue(ReminderNoticePlan.maintenanceAllowed("EDITED"));
    }

    @Test
    void mockNamesMatchTheThreePeople() {
        assertTrue(ReminderNoticeAudience.allowed(53L));
        assertTrue(ReminderNoticeAudience.allowed(54L));
        assertTrue(ReminderNoticeAudience.allowed(55L));
        assertTrue(ReminderNoticeAudience.allowed(92L));
        assertTrue(ReminderNoticeAudience.allowed(93L));
        assertFalse(ReminderNoticeAudience.allowed(110L));
        assertFalse(ReminderNoticeAudience.allowed(194L));
        assertFalse(ReminderNoticeAudience.allowed(null));
    }
}

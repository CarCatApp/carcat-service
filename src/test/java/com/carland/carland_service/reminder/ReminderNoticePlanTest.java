package com.carland.carland_service.reminder;

import org.junit.jupiter.api.Test;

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
    void mockNamesMatchTheThreePeople() {
        assertTrue(ReminderNoticeAudience.allowed("Ceyhun", "Abdullayev"));
        assertTrue(ReminderNoticeAudience.allowed("Jeyhun", "Abdullayev"));
        assertTrue(ReminderNoticeAudience.allowed("Aziz", "Niftalizade"));
        assertTrue(ReminderNoticeAudience.allowed("İsmayıl", "Bəşirov"));
        assertFalse(ReminderNoticeAudience.allowed("Nemat", "Mirzayev"));
    }
}

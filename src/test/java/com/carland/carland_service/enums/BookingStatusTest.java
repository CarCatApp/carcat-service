package com.carland.carland_service.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingStatusTest {

    @Test
    void autoAcceptedApiValue() {
        assertEquals("auto_accepted", BookingStatus.AUTO_ACCEPTED.apiValue());
    }

    @Test
    void occupyingIncludesAutoAcceptedAndStaffConfirmed() {
        assertTrue(BookingStatus.occupyingCapacity().contains("confirmed"));
        assertTrue(BookingStatus.occupyingCapacity().contains("auto_accepted"));
        assertEquals(2, BookingStatus.occupyingCapacity().size());
    }

    @Test
    void allowsChatForPendingAndReady() {
        assertTrue(BookingStatus.allowsChat("pending"));
        assertTrue(BookingStatus.allowsChat("confirmed"));
        assertTrue(BookingStatus.allowsChat("auto_accepted"));
        assertTrue(BookingStatus.allowsChat("accepted"));
        assertTrue(BookingStatus.allowsChat(" CONFIRMED "));
        assertFalse(BookingStatus.allowsChat("completed"));
        assertFalse(BookingStatus.allowsChat("cancelled"));
        assertFalse(BookingStatus.allowsChat("no_show"));
        assertFalse(BookingStatus.allowsChat(null));
    }
}

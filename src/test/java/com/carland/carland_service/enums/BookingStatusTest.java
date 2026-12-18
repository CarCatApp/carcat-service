package com.carland.carland_service.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void allowsChatForEveryStatus() {
        assertTrue(BookingStatus.allowsChat("pending"));
        assertTrue(BookingStatus.allowsChat("confirmed"));
        assertTrue(BookingStatus.allowsChat("auto_accepted"));
        assertTrue(BookingStatus.allowsChat("accepted"));
        assertTrue(BookingStatus.allowsChat(" CONFIRMED "));
        assertTrue(BookingStatus.allowsChat("completed"));
        assertTrue(BookingStatus.allowsChat("rejected"));
        assertTrue(BookingStatus.allowsChat("cancelled"));
        assertTrue(BookingStatus.allowsChat("canceled"));
        assertTrue(BookingStatus.allowsChat("no_show"));
        assertTrue(BookingStatus.allowsChat(null));
    }
}

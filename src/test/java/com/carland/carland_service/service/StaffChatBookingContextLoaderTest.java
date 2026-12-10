package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.ChatActiveBooking;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StaffChatBookingContextLoaderTest {

    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 12, 10, 12, 0, 0, 0, ZoneOffset.ofHours(4));

    @Test
    void ownActiveBookingStaysAndTheRestAreCounted() {
        ChatActiveBooking own = row(10L, "2026-12-20T10:00:00+04:00");
        ChatActiveBooking other = row(11L, "2026-12-11T09:00:00+04:00");

        StaffChatBookingContextLoader.Featured featured =
                StaffChatBookingContextLoader.choose(10L, List.of(other, own), NOW);

        assertEquals(10L, featured.bookingId());
        assertEquals(1, featured.otherActiveBookings());
    }

    @Test
    void cancelledThreadFallsForwardToTheNearestUpcoming() {
        ChatActiveBooking sooner = row(2L, "2026-12-11T09:00:00+04:00");
        ChatActiveBooking later = row(3L, "2026-12-31T10:00:00+04:00");

        StaffChatBookingContextLoader.Featured featured =
                StaffChatBookingContextLoader.choose(99L, List.of(later, sooner), NOW);

        assertEquals(2L, featured.bookingId());
        assertEquals(1, featured.otherActiveBookings());
    }

    @Test
    void noActiveBookingLeavesTheContextEmpty() {
        StaffChatBookingContextLoader.Featured featured =
                StaffChatBookingContextLoader.choose(5L, List.of(), NOW);

        assertNull(featured.bookingId());
        assertEquals(0, featured.otherActiveBookings());
    }

    @Test
    void vehicleJoinsBrandModelAndPlate() {
        assertEquals("Kia Sorento · 77 LJ 318",
                StaffChatBookingContextLoader.vehicleOf("Kia", "Sorento", "77LJ318"));
        assertEquals("Kia Sorento", StaffChatBookingContextLoader.vehicleOf("Kia", "Sorento", " "));
        assertNull(StaffChatBookingContextLoader.vehicleOf(" ", null, null));
    }

    private static ChatActiveBooking row(Long id, String start) {
        return new ChatActiveBooking(id, "CC-" + id, "confirmed", 7L, "Dövri qulluq",
                "Kia", "Sorento", 1L, OffsetDateTime.parse(start));
    }
}

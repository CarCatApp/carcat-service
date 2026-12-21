package com.carland.carland_service.reminder;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReminderNoticeTextTest {

    @Test
    void fillsPlaceholdersAndKeepsOnePlate() {
        assertEquals(
                "Yağ üçün 10% qalıb. Hyundai Sonata (10 BD 311)",
                ReminderNoticeText.fillBody(
                        "{part} üçün 10% qalıb. {car} ({plate})",
                        "Yağ",
                        "Hyundai Sonata",
                        "10 BD 311"));
    }

    @Test
    void appendsPlateWhenTemplateHasNone() {
        assertEquals(
                "Gecikmə Hyundai Sonata avtomobilində (10 BD 311)",
                ReminderNoticeText.fillBody(
                        "Gecikmə {car} avtomobilində",
                        "",
                        "Hyundai Sonata",
                        "10 BD 311"));
    }

    @Test
    void sameBrandModelStillGetsItsOwnPlate() {
        String first = ReminderNoticeText.fillBody("{car}", "", "Hyundai Sonata", "10 BD 311");
        String second = ReminderNoticeText.fillBody("{car}", "", "Hyundai Sonata", "90 AA 001");
        assertEquals("Hyundai Sonata (10 BD 311)", first);
        assertEquals("Hyundai Sonata (90 AA 001)", second);
    }
}

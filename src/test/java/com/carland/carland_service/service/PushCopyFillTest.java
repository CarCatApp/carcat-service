package com.carland.carland_service.service;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PushCopyFillTest {

    @Test
    void fillsNameBrandAndModel() {
        PushCopyFill.Values values = new PushCopyFill.Values("nemət", "Mirzəyev", "BYD", "Song", "+994501112233");
        String text = PushCopyFill.fill("{ad}, {marka} {model} avtomobilinizin dövri qulluq vaxtıdır.", values);
        assertEquals("Nemət, BYD Song avtomobilinizin dövri qulluq vaxtıdır.", text);
    }

    @Test
    void emptyNameUsesFallback() {
        PushCopyFill.Values values = new PushCopyFill.Values("  ", null, "BYD", "Song", null);
        assertEquals("Hörmətli müştəri, vaxtıdır.", PushCopyFill.fill("{ad}, vaxtıdır.", values));
        assertEquals("Salam, vaxtıdır.", PushCopyFill.fill("{ad|Salam}, vaxtıdır.", values));
    }

    @Test
    void nameAndSurnameAreTitleCase() {
        PushCopyFill.Values values = new PushCopyFill.Values("ƏZİZ", "NİFTALIZADƏ", null, null, null);
        assertEquals("Əziz Niftalızadə", PushCopyFill.fill("{ad} {soyad}", values));
    }

    @Test
    void detectsPlaceholders() {
        assertTrue(PushCopyFill.needsFill("Salam {ad}"));
        assertTrue(PushCopyFill.needsFill("Salam {endirim}"));
        assertFalse(PushCopyFill.needsFill("Salam"));
    }

    @Test
    void fillsAnyExcelColumn() {
        Map<String, String> row = Map.of(
                "ad", "Aslan Ehmedov",
                "marka", "Kia",
                "model", "Sorento",
                "endirim", "5%"
        );
        assertEquals(
                "Hörmətli Aslan Ehmedov, Kia Sorento üçün 5% endirim mövcuddur",
                PushCopyFill.fill("Hörmətli {ad}, {marka} {model} üçün {endirim} endirim mövcuddur", row)
        );
    }
}

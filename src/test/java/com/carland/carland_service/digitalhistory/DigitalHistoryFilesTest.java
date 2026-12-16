package com.carland.carland_service.digitalhistory;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class DigitalHistoryFilesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 16);

    @Test
    void filenameUsesMakeModelAndDate() {
        assertEquals("CarCat_Toyota_Camry_2026-12-16.pdf", DigitalHistoryFiles.filename("Toyota", "Camry", DAY));
        assertEquals("CarCat_Toyota_Land_Cruiser_2026-12-16.pdf",
                DigitalHistoryFiles.filename("Toyota", "Land Cruiser", DAY));
        assertEquals("CarCat_Mercedes-Benz_C-Class_2026-12-16.pdf",
                DigitalHistoryFiles.filename("Mercedes-Benz", "C-Class", DAY));
    }

    @Test
    void azerbaijaniLettersBecomeLatinAndUnsafeCharactersDrop() {
        assertEquals("Sahin", DigitalHistoryFiles.slug("Şahin"));
        assertEquals("Gelecek", DigitalHistoryFiles.slug("Gələcək"));
        assertEquals("Eliyev", DigitalHistoryFiles.slug("Əliyev"));
        assertEquals("Cicek", DigitalHistoryFiles.slug("Çiçək"));
        assertEquals("Ugur", DigitalHistoryFiles.slug("Uğur"));
        assertEquals("Oguz", DigitalHistoryFiles.slug("Öğüz"));
        assertEquals("ABCD", DigitalHistoryFiles.slug("A/B:C*D?\"<>|\\"));
        assertEquals("CarCat_Sahin_2026-12-16.pdf", DigitalHistoryFiles.filename("Şahin", " ", DAY));
        assertEquals("CarCat_2026-12-16.pdf", DigitalHistoryFiles.filename("  ", null, DAY));
    }

    @Test
    void dispositionIsAttachmentAndUsesThePrintedDay() {
        String header = DigitalHistoryFiles.contentDisposition(report("16.12.2026", "Toyota", "Camry"));

        assertEquals("attachment; filename=\"CarCat_Toyota_Camry_2026-12-16.pdf\"", header);
        assertFalse(header.contains("digital-history.pdf"));
    }

    private static DigitalHistoryReport report(String generatedOn, String brand, String model) {
        return new DigitalHistoryReport(
                generatedOn, brand, model, brand + " " + model, "", "", "", "", "", "", "", "", "",
                "", "", 0, "", 0, List.of(), "", List.of(),
                "", "", "az", "", "", "", List.of(), true, null);
    }
}

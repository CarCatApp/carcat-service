package com.carland.carland_service.digitalhistory;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DigitalHistoryPdfAmountsTest {

    @Test
    void hiddenAmountsLeaveTheServiceAndDropEveryMoneyLine() throws Exception {
        DigitalHistoryPdf pdf = new DigitalHistoryPdf();
        String shown = text(pdf.render(report(true)));
        String hidden = text(pdf.render(report(false).withoutAmounts()));

        assertTrue(shown.contains("Oil change"));
        assertTrue(shown.contains("120,00"));
        assertTrue(shown.contains("Total service cost"));
        assertTrue(hidden.contains("Oil change"));
        assertFalse(hidden.contains("120,00"));
        assertFalse(hidden.contains("AZN"));
        assertFalse(hidden.contains("Total service cost"));
        assertFalse(hidden.contains("total cost"));
        assertFalse(hidden.contains("Amount"));
    }

    private static String text(byte[] bytes) throws Exception {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static DigitalHistoryReport report(boolean includeAmounts) {
        return new DigitalHistoryReport(
                "16.12.2026", "Toyota", "Camry", "Toyota Camry", "10-AA-100", "VIN123", "2020", "",
                "", "", "", "", "", "10 000 km", "01.01.2026", 1, "", 1,
                List.of(new DigitalHistoryReport.VisitBlock(
                        "10 000 km", "01.01.2026", "Center", "Baku", null, null,
                        List.of(), List.of(), null, List.of(), List.of("Oil change"),
                        "120,00 AZN", false)),
                "120,00 AZN",
                List.of(new DigitalHistoryReport.CenterBlock("Center", "Baku", "", "", 1, "120,00 AZN")),
                "CC-2026-K7Q2M9X4TA", "16.12.2026 09:00", "en", "", "Baku", "", List.of(),
                includeAmounts, null);
    }
}

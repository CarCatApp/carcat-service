package com.carland.carland_service.digitalhistory;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DigitalHistoryPdfMileageTest {

    private static final float LEFT = 48.2f;
    private static final float CONTENT_W = 498.9f;
    private static final float COL = CONTENT_W / 3f;
    private static final float VISIT_CARD_LEFT = LEFT + 104.8f;

    @Test
    void kmAndMileStayInsideCoverColumnAndVisitRail() throws Exception {
        byte[] pdf = new DigitalHistoryPdf().render(report());
        List<Hit> hits = hits(pdf);

        assertTrue(hits.stream().anyMatch(hit -> hit.text.contains("154 320 km")));
        assertTrue(hits.stream().anyMatch(hit -> hit.text.contains("95 890 mi")));

        float coverRight = LEFT + COL - 8f;
        List<Hit> coverMiles = hits.stream()
                .filter(hit -> hit.page == 1 && hit.text.contains("95 890 mi"))
                .toList();
        assertFalse(coverMiles.isEmpty());
        for (Hit hit : coverMiles) {
            assertTrue(hit.right() <= coverRight,
                    "cover mile overflow: " + hit.text + " right=" + hit.right());
        }

        List<Hit> visitMiles = hits.stream()
                .filter(hit -> hit.page > 1 && hit.text.contains("95 890 mi"))
                .toList();
        assertFalse(visitMiles.isEmpty());
        for (Hit hit : visitMiles) {
            assertTrue(hit.x >= LEFT - 1f, "visit mile left of page: " + hit.x);
            assertTrue(hit.right() <= VISIT_CARD_LEFT - 4f,
                    "visit mile overlaps card: " + hit.text + " right=" + hit.right());
        }
    }

    private static List<Hit> hits(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            Collector collector = new Collector();
            collector.setSortByPosition(true);
            collector.getText(document);
            return collector.hits;
        }
    }

    private static DigitalHistoryReport report() {
        return new DigitalHistoryReport(
                "23.12.2026", "Hyundai", "Elantra", "Hyundai Elantra", "77 KQ 126", "SNPD84LP9JH358526",
                "2018", "Tünd göy metalik", "2 000 sm³", "", "Sedan", "", "",
                "154 320 km · 95 890 mi", "23.12.2026", 1, "", 1,
                List.of(new DigitalHistoryReport.VisitBlock(
                        "154 320 km", "23.12.2026", "Hyper Servis Babək", "Babək pr. 43A",
                        null, null, List.of(), List.of(), null, List.of(),
                        List.of("Mühərrik yağının dəyişdirilməsi"),
                        "", false)),
                "",
                List.of(new DigitalHistoryReport.CenterBlock("Hyper Servis Babək", "Babək pr. 43A", "", "", 1, "")),
                "CC-2026-XSYRK3Z7LE", "23.12.2026 21:11", "az", "23.12.2026", "Bakı", "", List.of(),
                false, null);
    }

    private record Hit(int page, String text, float x, float width) {
        float right() {
            return x + width;
        }
    }

    private static final class Collector extends PDFTextStripper {
        private final List<Hit> hits = new ArrayList<>();
        private int page;

        private Collector() throws IOException {
        }

        @Override
        protected void startPage(PDPage page) throws IOException {
            this.page++;
            super.startPage(page);
        }

        @Override
        protected void writeString(String text, List<TextPosition> positions) {
            if (positions == null || positions.isEmpty() || text == null || text.isBlank()) {
                return;
            }
            TextPosition first = positions.get(0);
            TextPosition last = positions.get(positions.size() - 1);
            float x = first.getXDirAdj();
            float right = last.getXDirAdj() + last.getWidthDirAdj();
            hits.add(new Hit(page, text, x, right - x));
        }
    }
}

package com.carland.carland_service.digitalhistory;

import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DigitalHistoryIssuerTest {

    @Mock DigitalHistoryReportLoader loader;
    @Mock DigitalHistoryIssueRepository reports;

    private DigitalHistoryIssuer issuer;

    @BeforeEach
    void setUp() {
        issuer = new DigitalHistoryIssuer(loader, reports, new DigitalHistoryCodes(), new ObjectMapper());
    }

    @Test
    void openReloadsTheCarAndDropsMoneyWhenHidden() {
        when(reports.findById(3L)).thenReturn(Optional.of(row(false)));
        when(loader.load(7L, "az")).thenReturn(money("Yeni model"));

        DigitalHistoryReport report = issuer.find(3L).orElseThrow();

        assertEquals("Yeni model", report.model());
        assertEquals("10 000 km", report.visits().get(0).mileage());
        assertEquals("Oil change", report.visits().get(0).plainLines().get(0));
        assertFalse(report.includeAmounts());
        assertEquals("", report.grandTotal());
        assertEquals("", report.visits().get(0).total());
        assertEquals("", report.centers().get(0).total());
    }

    @Test
    void oldLinkWithoutTheFlagStillShowsAmounts() {
        DigitalHistoryIssue stored = row(true);
        stored.setIncludeAmounts(null);
        when(reports.findByCode("CC-2026-K7Q2M9X4TA")).thenReturn(Optional.of(stored));
        when(loader.load(7L, "az")).thenReturn(money("Camry"));

        DigitalHistoryReport report = issuer.findByCode("CC-2026-K7Q2M9X4TA").orElseThrow();

        assertTrue(report.includeAmounts());
        assertEquals("120,00 AZN", report.grandTotal());
        assertEquals("120,00 AZN", report.visits().get(0).total());
    }

    @Test
    void missingCarClosesTheLink() {
        when(reports.findById(3L)).thenReturn(Optional.of(row(true)));
        when(loader.load(7L, "az")).thenThrow(new ResourceNotFoundException("yox"));

        assertTrue(issuer.find(3L).isEmpty());
    }

    private static DigitalHistoryIssue row(boolean includeAmounts) {
        DigitalHistoryIssue row = new DigitalHistoryIssue();
        row.setId(3L);
        row.setCode("CC-2026-K7Q2M9X4TA");
        row.setCarId(7L);
        row.setLang("az");
        row.setIssuedAt(LocalDateTime.of(2026, 12, 1, 9, 0));
        row.setIncludeAmounts(includeAmounts);
        return row;
    }

    private static DigitalHistoryReport money(String model) {
        return new DigitalHistoryReport(
                "16.12.2026", "Toyota", model, "Toyota " + model, "", "", "", "", "", "", "", "", "",
                "10 000 km", "01.01.2026", 1, "", 1,
                List.of(new DigitalHistoryReport.VisitBlock(
                        "10 000 km", "01.01.2026", "Center", "", null, null,
                        List.of(), List.of(), null, List.of(), List.of("Oil change"),
                        "120,00 AZN", false)),
                "120,00 AZN",
                List.of(new DigitalHistoryReport.CenterBlock("Center", "", "", "", 1, "120,00 AZN")),
                "", "", "az", "", "", "", List.of(),
                true, null);
    }
}

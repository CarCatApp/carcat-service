package com.carland.carland_service.service.impl;

import com.carland.carland_service.dto.response.VisitHistoryItemResponse;
import com.carland.carland_service.dto.response.VisitServiceLineResponse;
import com.carland.carland_service.entity.Visit;
import com.carland.carland_service.entity.VisitServiceLine;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PartnerServiceVisitUpdateServiceImplTest {

    @Test
    void putDropsAServiceCodeThatIsNoLongerInThePayload() {
        Visit visit = new Visit();
        visit.addService(line(7, "ENGINE_OIL"));
        visit.addService(line(9, "OTHER"));
        VisitHistoryItemResponse item = VisitHistoryItemResponse.builder()
                .services(List.of(VisitServiceLineResponse.builder()
                        .serviceCode(7)
                        .universalServiceId("ENGINE_OIL")
                        .build()))
                .build();

        int removed = PartnerServiceVisitUpdateServiceImpl.removeLinesMissingFromPayload(visit, item);

        assertEquals(1, removed);
        assertEquals(1, visit.getServices().size());
        assertEquals(7, visit.getServices().get(0).getServiceCode());
    }

    @Test
    void putKeepsTheLineWhenTheSameServiceArrivesUnderItsCode() {
        Visit visit = new Visit();
        visit.addService(line(7, "ENGINE_OIL"));
        VisitHistoryItemResponse item = VisitHistoryItemResponse.builder()
                .services(List.of(VisitServiceLineResponse.builder()
                        .serviceCode(7)
                        .universalServiceId("ENGINE_OIL")
                        .build()))
                .build();

        int removed = PartnerServiceVisitUpdateServiceImpl.removeLinesMissingFromPayload(visit, item);

        assertEquals(0, removed);
        assertEquals(1, visit.getServices().size());
    }

    private static VisitServiceLine line(int code, String universalServiceId) {
        return VisitServiceLine.builder()
                .serviceCode(code)
                .universalServiceId(universalServiceId)
                .build();
    }
}

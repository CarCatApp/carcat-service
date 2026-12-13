package com.carland.carland_service.service;

import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Percentage;
import com.carland.carland_service.entity.Visit;
import com.carland.carland_service.entity.VisitServiceLine;
import com.carland.carland_service.enums.PercentageStatus;
import com.carland.carland_service.repository.PercentageRepository;
import com.carland.carland_service.repository.ServiceEntityRepository;
import com.carland.carland_service.repository.VisitRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HyperPercentageSyncServiceTest {

    @Mock PercentageRepository percentageRepository;
    @Mock VisitRepository visitRepository;
    @Mock ServiceEntityRepository serviceEntityRepository;
    @Mock ReminderNoticeLedger reminderNoticeLedger;

    HyperPercentageSyncService service;
    Car car;

    @BeforeEach
    void setUp() {
        service = new HyperPercentageSyncService(
                percentageRepository, visitRepository, serviceEntityRepository, reminderNoticeLedger);
        car = Car.builder().carId(5L).mileage(42_580L).build();
    }

    @Test
    void forcedReloadDoesNotRollANewerPanelWriteBackToAnOlderVisit() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 10, 20), 42_580);
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit older = hyperVisit(1L, 50L, LocalDate.of(2026, 1, 1), 10_000);
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(older));

        service.resyncFromVisits(car, List.of(older));

        verify(percentageRepository, never()).save(any());
        assertEquals(LocalDate.of(2026, 10, 20), percentage.getLastServiceDate());
        assertEquals(42_580, percentage.getLastServiceKm());
    }

    @Test
    void forcedReloadStillAppliesANewerVisitEvenWhenItsMileageIsLower() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 10, 20), 73_000);
        percentage.setPartnerRecordId("50");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit newer = hyperVisit(2L, 80L, LocalDate.of(2026, 11, 15), 70_000);
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(newer));

        service.resyncFromVisits(car, List.of(newer));

        verify(percentageRepository).save(percentage);
        assertEquals(70_000, percentage.getLastServiceKm());
        assertEquals(LocalDate.of(2026, 11, 15), percentage.getLastServiceDate());
    }

    @Test
    void forcedReloadStillAppliesANewerVisit() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 1, 1), 10_000);
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit newer = hyperVisit(2L, 80L, LocalDate.of(2026, 10, 20), 42_580);
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(newer));

        service.resyncFromVisits(car, List.of(newer));

        verify(percentageRepository).save(percentage);
        assertEquals(LocalDate.of(2026, 10, 20), percentage.getLastServiceDate());
        assertEquals(42_580, percentage.getLastServiceKm());
    }

    @Test
    void forcedReloadDoesNotRollSameRecordMileageBackwards() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 11, 15), 73_000);
        percentage.setPartnerRecordId("50");
        percentage.setNextServiceKm(73_000);
        percentage.setNextServiceDate(LocalDate.of(2027, 5, 15));
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit same = hyperVisit(1L, 50L, LocalDate.of(2026, 11, 15), 66_000);
        same.getServices().get(0).setDoneKm(66_000);
        same.getServices().get(0).setNextServiceMileage(73_000);
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(same));

        service.resyncFromVisits(car, List.of(same));

        verify(percentageRepository, never()).save(any());
        verify(visitRepository).save(same);
        assertEquals(73_000, percentage.getLastServiceKm());
        assertEquals(73_000, percentage.getNextServiceKm());
        assertEquals(LocalDate.of(2027, 5, 15), percentage.getNextServiceDate());
        assertEquals(73_000, same.getLastServiceMileage());
        assertEquals(73_000, same.getServices().get(0).getDoneKm());
    }

    @Test
    void forcedReloadAppliesHigherMileageOnTheSameHyperRecord() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 11, 15), 66_000);
        percentage.setPartnerRecordId("50");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit same = hyperVisit(1L, 50L, LocalDate.of(2026, 11, 15), 73_000);
        same.getServices().get(0).setNextServiceMileage(80_000);
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(same));

        service.resyncFromVisits(car, List.of(same));

        verify(percentageRepository).save(percentage);
        verify(visitRepository, never()).save(any());
        assertEquals(73_000, percentage.getLastServiceKm());
        assertEquals(80_000, percentage.getNextServiceKm());
    }

    @Test
    void forcedReloadStillRefreshesTheSameHyperRecord() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 10, 20), 42_580);
        percentage.setPartnerRecordId("50");
        percentage.setNextServiceKm(null);
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit same = hyperVisit(1L, 50L, LocalDate.of(2026, 10, 20), 42_580);
        same.getServices().get(0).setNextServiceMileage(60_000);
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(same));

        service.resyncFromVisits(car, List.of(same));

        verify(percentageRepository).save(percentage);
        assertEquals(60_000, percentage.getNextServiceKm());
    }

    @Test
    void plainSyncDoesNotRewriteTheSameRecord() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 10, 20), 42_580);
        percentage.setPartnerRecordId("50");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit same = hyperVisit(1L, 50L, LocalDate.of(2026, 10, 20), 42_580);

        service.syncFromVisits(car, List.of(same));

        verify(percentageRepository, never()).save(any());
    }

    @Test
    void forcedReloadDoesNotOverwriteCustomerNextWithSameHyperRecord() {
        Percentage percentage = customerEditedPercentage(LocalDate.of(2026, 10, 17), 93_473, 111_111, LocalDate.of(2030, 5, 22));
        percentage.setPartnerRecordId("24554");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit same = hyperVisit(1L, 24554L, LocalDate.of(2026, 10, 17), 93_473);
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(same));

        service.resyncFromVisits(car, List.of(same));

        verify(percentageRepository, never()).save(any());
        assertEquals(PercentageStatus.EDITED_BY_CUSTOMER.name(), percentage.getStatus());
        assertEquals(111_111, percentage.getNextServiceKm());
        assertEquals(LocalDate.of(2030, 5, 22), percentage.getNextServiceDate());
    }

    @Test
    void plainSyncDoesNotOverwriteCustomerNextWithSameHyperRecord() {
        Percentage percentage = customerEditedPercentage(LocalDate.of(2026, 10, 17), 93_473, 111_111, LocalDate.of(2030, 5, 22));
        percentage.setPartnerRecordId("24554");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit same = hyperVisit(1L, 24554L, LocalDate.of(2026, 10, 17), 93_473);

        service.syncFromVisits(car, List.of(same));

        verify(percentageRepository, never()).save(any());
        assertEquals(111_111, percentage.getNextServiceKm());
    }

    @Test
    void forcedReloadAppliesNewerPartnerVisitOverCustomerEdit() {
        Percentage percentage = customerEditedPercentage(LocalDate.of(2026, 10, 17), 93_473, 111_111, LocalDate.of(2030, 5, 22));
        percentage.setPartnerRecordId("24554");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit newer = hyperVisit(2L, 99999L, LocalDate.of(2026, 11, 16), 95_048);
        newer.getServices().get(0).setNextServiceMileage(105_048);
        newer.getServices().get(0).setNextServiceDate(LocalDate.of(2027, 5, 16));
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(newer));

        service.resyncFromVisits(car, List.of(newer));

        verify(percentageRepository).save(percentage);
        assertEquals(PercentageStatus.EDITED_BY_PARTNER.name(), percentage.getStatus());
        assertEquals(95_048, percentage.getLastServiceKm());
        assertEquals(105_048, percentage.getNextServiceKm());
        assertEquals(LocalDate.of(2027, 5, 16), percentage.getNextServiceDate());
    }

    @Test
    void removedServiceFallsBackToTheOlderVisit() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 8, 27), 18_200);
        percentage.setPartnerRecordId("22825");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit current = hyperVisit(2L, 22825L, LocalDate.of(2026, 8, 27), 18_200);
        current.getServices().clear();
        Visit older = hyperVisit(1L, 100L, LocalDate.of(2026, 1, 1), 8_000);
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(current, older));

        service.reconcileRemovedServices(car, current);

        verify(percentageRepository).saveAll(List.of(percentage));
        assertEquals(8_000, percentage.getLastServiceKm());
        assertEquals(LocalDate.of(2026, 1, 1), percentage.getLastServiceDate());
        assertEquals("100", percentage.getPartnerRecordId());
        assertEquals(PercentageStatus.EDITED_BY_PARTNER.name(), percentage.getStatus());
    }

    @Test
    void removedServiceClearsTheCardWhenThisVisitWasTheOnlyOne() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 8, 27), 18_200);
        percentage.setPartnerRecordId("22825");
        percentage.setNextServiceKm(28_200);
        percentage.setKmPercentage(40);
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit current = hyperVisit(2L, 22825L, LocalDate.of(2026, 8, 27), 18_200);
        current.getServices().clear();
        when(visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)).thenReturn(List.of(current));

        service.reconcileRemovedServices(car, current);

        verify(percentageRepository).saveAll(List.of(percentage));
        assertEquals(PercentageStatus.CREATED.name(), percentage.getStatus());
        assertNull(percentage.getLastServiceKm());
        assertNull(percentage.getNextServiceKm());
        assertNull(percentage.getPartnerRecordId());
        assertNull(percentage.getKmPercentage());
    }

    @Test
    void removedServiceLeavesACardWrittenByANewerVisit() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 11, 1), 20_000);
        percentage.setPartnerRecordId("30000");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit current = hyperVisit(2L, 22825L, LocalDate.of(2026, 8, 27), 18_200);
        current.getServices().clear();

        service.reconcileRemovedServices(car, current);

        verify(percentageRepository, never()).saveAll(any());
        assertEquals(20_000, percentage.getLastServiceKm());
        assertEquals("30000", percentage.getPartnerRecordId());
    }

    @Test
    void removedServiceLeavesACustomerEdit() {
        Percentage percentage = customerEditedPercentage(
                LocalDate.of(2026, 8, 27), 18_200, 30_000, LocalDate.of(2027, 1, 1));
        percentage.setPartnerRecordId("22825");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit current = hyperVisit(2L, 22825L, LocalDate.of(2026, 8, 27), 18_200);
        current.getServices().clear();

        service.reconcileRemovedServices(car, current);

        verify(percentageRepository, never()).saveAll(any());
        assertEquals(PercentageStatus.EDITED_BY_CUSTOMER.name(), percentage.getStatus());
        assertEquals(18_200, percentage.getLastServiceKm());
    }

    @Test
    void serviceStillListedUnderANewCodeIsNotCleared() {
        Percentage percentage = panelPercentage(LocalDate.of(2026, 8, 27), 18_200);
        percentage.setPartnerRecordId("22825");
        when(percentageRepository.findAllByCarId(5L)).thenReturn(List.of(percentage));
        Visit current = hyperVisit(2L, 22825L, LocalDate.of(2026, 8, 27), 18_200);
        current.getServices().get(0).setServiceCode(99);

        service.reconcileRemovedServices(car, current);

        verify(percentageRepository, never()).saveAll(any());
        assertEquals(18_200, percentage.getLastServiceKm());
        assertEquals("22825", percentage.getPartnerRecordId());
    }

    private Percentage customerEditedPercentage(LocalDate lastDate, int lastKm, int nextKm, LocalDate nextDate) {
        return Percentage.builder()
                .id(3L)
                .carId(5L)
                .serviceNameEn("Engine oil & filter")
                .intervalKm(10_000L)
                .intervalMonth(6)
                .lastServiceDate(lastDate)
                .lastServiceKm(lastKm)
                .nextServiceKm(nextKm)
                .nextServiceDate(nextDate)
                .status(PercentageStatus.EDITED_BY_CUSTOMER.name())
                .build();
    }

    private Percentage panelPercentage(LocalDate lastDate, int lastKm) {
        return Percentage.builder()
                .id(3L)
                .carId(5L)
                .serviceNameEn("Engine oil & filter")
                .intervalKm(10_000L)
                .intervalMonth(12)
                .lastServiceDate(lastDate)
                .lastServiceKm(lastKm)
                .status(PercentageStatus.EDITED_BY_PARTNER.name())
                .partnerRecordId("visit:100")
                .build();
    }

    private Visit hyperVisit(Long id, Long recordId, LocalDate date, int km) {
        Visit visit = Visit.builder()
                .id(id)
                .hyperRecordId(recordId)
                .car(car)
                .lastServiceDate(date)
                .lastServiceMileage(km)
                .build();
        visit.addService(VisitServiceLine.builder()
                .universalServiceId("ENGINE_OIL")
                .build());
        return visit;
    }
}

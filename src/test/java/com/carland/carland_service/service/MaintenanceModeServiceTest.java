package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.MaintenanceUpdateRequest;
import com.carland.carland_service.dto.response.AppStatusResponse;
import com.carland.carland_service.dto.response.MaintenanceAdminResponse;
import com.carland.carland_service.entity.AppMaintenance;
import com.carland.carland_service.entity.FeatureFlagAudit;
import com.carland.carland_service.enums.FeatureFlagState;
import com.carland.carland_service.enums.UserRoles;
import com.carland.carland_service.repository.AppMaintenanceRepository;
import com.carland.carland_service.repository.FeatureFlagAuditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaintenanceModeServiceTest {

    @Mock
    AppMaintenanceRepository repository;

    @Mock
    FeatureFlagAuditRepository auditRepository;

    MaintenanceModeService service;

    @BeforeEach
    void setUp() {
        service = new MaintenanceModeService(repository, auditRepository);
    }

    @Test
    void emptyAdminFormUsesDefaultCopy() {
        when(repository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        MaintenanceAdminResponse admin = service.admin();

        assertFalse(admin.isEnabled());
        assertEquals(MaintenanceModeService.TITLE_AZ, admin.getTitleAz());
        assertEquals(MaintenanceModeService.TITLE_EN, admin.getTitleEn());
        assertEquals("", admin.getEndTime());
        verify(repository, never()).save(any());
    }

    @Test
    void offStatusHidesCopy() {
        when(repository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        AppStatusResponse status = service.publicStatus("en");

        assertFalse(status.isMaintenance());
        assertNull(status.getTitle());
        assertNull(status.getMessage());
        assertNull(status.getExpectedEndAt());
    }

    @Test
    void onStatusFollowsLanguageAndCachesTheRead() {
        AppMaintenance row = AppMaintenance.builder()
                .id(1L)
                .enabled(true)
                .titleAz("AZ başlıq")
                .titleEn("EN title")
                .messageAz("AZ mesaj")
                .messageEn("EN message")
                .expectedEndAt(MaintenanceClock.baku("2026-12-03", "23:00"))
                .build();
        when(repository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(row));

        AppStatusResponse en = service.publicStatus("en-US,en;q=0.8");
        AppStatusResponse az = service.publicStatus("ru");

        assertTrue(en.isMaintenance());
        assertEquals("EN title", en.getTitle());
        assertEquals("EN message", en.getMessage());
        assertEquals("2026-12-03T23:00:00+04:00", en.getExpectedEndAt());
        assertEquals("AZ başlıq", az.getTitle());
        verify(repository, times(1)).findFirstByOrderByIdAsc();
    }

    @Test
    void updateTurnsOnWritesAuditAndDropsTheCache() {
        AtomicReference<AppMaintenance> stored = new AtomicReference<>();
        when(repository.findFirstByOrderByIdAsc()).thenAnswer(inv -> Optional.ofNullable(stored.get()));
        when(repository.save(any())).thenAnswer(inv -> {
            AppMaintenance row = inv.getArgument(0);
            row.setId(1L);
            stored.set(row);
            return row;
        });

        service.publicStatus("az");
        service.publicStatus("en");

        MaintenanceUpdateRequest request = new MaintenanceUpdateRequest();
        request.setEnabled(true);
        request.setEndDate("2026-12-03");
        request.setEndTime("23:00");
        MaintenanceAdminResponse saved = service.update(request, "994501112233");

        assertTrue(saved.isEnabled());
        assertEquals(MaintenanceModeService.TITLE_AZ, saved.getTitleAz());
        assertEquals("23:00", saved.getEndTime());
        assertEquals("2026-12-03T23:00:00+04:00", saved.getExpectedEndAt());

        ArgumentCaptor<FeatureFlagAudit> audit = ArgumentCaptor.forClass(FeatureFlagAudit.class);
        verify(auditRepository).save(audit.capture());
        assertEquals(MaintenanceModeService.FLAG_NAME, audit.getValue().getFlagName());
        assertEquals(FeatureFlagState.ENABLED, audit.getValue().getNewState());
        assertNull(audit.getValue().getOldState());
        assertEquals("994501112233", audit.getValue().getActor());
        assertEquals(UserRoles.USER, audit.getValue().getRole());

        AppStatusResponse after = service.publicStatus("en");
        assertTrue(after.isMaintenance());
        assertEquals(MaintenanceModeService.TITLE_EN, after.getTitle());
        verify(repository, times(3)).findFirstByOrderByIdAsc();
    }

    @Test
    void halfFilledEndIsRejected() {
        MaintenanceUpdateRequest request = new MaintenanceUpdateRequest();
        request.setEnabled(true);
        request.setEndDate("2026-12-03");

        assertThrows(IllegalArgumentException.class, () -> service.update(request, "994"));
        verify(repository, never()).save(any());
        verify(auditRepository, never()).save(any());
    }
}

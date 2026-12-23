package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.AppIconCampaignWriteRequest;
import com.carland.carland_service.dto.response.AppIconPublicResponse;
import com.carland.carland_service.entity.AppIconCampaign;
import com.carland.carland_service.entity.FeatureFlag;
import com.carland.carland_service.entity.FeatureFlagRoleState;
import com.carland.carland_service.enums.AppIconKey;
import com.carland.carland_service.enums.FeatureFlagState;
import com.carland.carland_service.enums.UserRoles;
import com.carland.carland_service.repository.AppIconCampaignAuditRepository;
import com.carland.carland_service.repository.AppIconCampaignRepository;
import com.carland.carland_service.repository.FeatureFlagRepository;
import com.carland.carland_service.repository.FeatureFlagRoleStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppIconCampaignServiceTest {

    private static final ZoneOffset BAKU = ZoneOffset.ofHours(4);
    private static final OffsetDateTime NOW = OffsetDateTime.of(2027, 3, 20, 0, 0, 0, 0, BAKU);

    @Mock
    AppIconCampaignRepository campaignRepository;
    @Mock
    AppIconCampaignAuditRepository auditRepository;
    @Mock
    FeatureFlagRepository flagRepository;
    @Mock
    FeatureFlagRoleStateRepository roleStateRepository;
    @Mock
    AppIconCampaignLock lock;

    AppIconCampaignService service;
    FeatureFlag flag;

    @BeforeEach
    void setUp() {
        service = new AppIconCampaignService(
                campaignRepository, auditRepository, flagRepository, roleStateRepository, lock,
                Clock.fixed(NOW.toInstant(), MaintenanceClock.BAKU));
        flag = FeatureFlag.builder().id(9L).name(AppIconCampaignService.FLAG_NAME).build();
    }

    @Test
    void startInstantIsIncludedAndEndInstantIsExcluded() {
        flagOn();
        when(campaignRepository.findByEnabledTrue()).thenReturn(List.of(campaign(
                1L, AppIconKey.NOVRUZ, NOW, NOW.plusDays(7), true)));

        AppIconPublicResponse atStart = service.resolve();
        assertEquals("NOVRUZ", atStart.getKey());
        assertEquals("2027-03-20T00:00:00+04:00", atStart.getStartsAt());
        assertEquals("2027-03-27T00:00:00+04:00", atStart.getEndsAt());

        service = serviceAt(NOW.plusDays(7));
        flagOn();
        when(campaignRepository.findByEnabledTrue()).thenReturn(List.of(campaign(
                1L, AppIconKey.NOVRUZ, NOW, NOW.plusDays(7), true)));
        assertNull(service.resolve());
    }

    @Test
    void utcClockStillReturnsBakuOffset() {
        service = new AppIconCampaignService(
                campaignRepository, auditRepository, flagRepository, roleStateRepository, lock,
                Clock.fixed(NOW.toInstant(), ZoneOffset.UTC));
        flagOn();
        OffsetDateTime startUtc = NOW.withOffsetSameInstant(ZoneOffset.UTC);
        when(campaignRepository.findByEnabledTrue()).thenReturn(List.of(campaign(
                1L, AppIconKey.NEW_YEAR, startUtc, startUtc.plusDays(2), true)));

        AppIconPublicResponse icon = service.resolve();
        assertEquals("NEW_YEAR", icon.getKey());
        assertEquals("2027-03-20T00:00:00+04:00", icon.getStartsAt());
        assertEquals("2027-03-22T00:00:00+04:00", icon.getEndsAt());
    }

    @Test
    void upcomingWithinSevenDaysIsReturnedAndLaterOneIsNot() {
        flagOn();
        OffsetDateTime inSixDays = NOW.plusDays(6);
        when(campaignRepository.findByEnabledTrue()).thenReturn(List.of(campaign(
                2L, AppIconKey.NEW_YEAR, inSixDays, inSixDays.plusDays(3), true)));
        assertEquals("NEW_YEAR", service.resolve().getKey());

        service = serviceAt(NOW);
        flagOn();
        OffsetDateTime inEightDays = NOW.plusDays(8);
        when(campaignRepository.findByEnabledTrue()).thenReturn(List.of(campaign(
                3L, AppIconKey.NOVRUZ, inEightDays, inEightDays.plusDays(2), true)));
        assertNull(service.resolve());
    }

    @Test
    void activeCampaignWinsOverUpcoming() {
        flagOn();
        when(campaignRepository.findByEnabledTrue()).thenReturn(List.of(
                campaign(1L, AppIconKey.NOVRUZ, NOW.minusDays(1), NOW.plusDays(1), true),
                campaign(2L, AppIconKey.NEW_YEAR, NOW.plusDays(2), NOW.plusDays(4), true)));

        assertEquals("NOVRUZ", service.resolve().getKey());
    }

    @Test
    void disabledCampaignIsIgnored() {
        flagOn();
        when(campaignRepository.findByEnabledTrue()).thenReturn(List.of());
        assertNull(service.resolve());
    }

    @Test
    void missingOrDisabledFlagReturnsNull() {
        when(flagRepository.findByName(AppIconCampaignService.FLAG_NAME)).thenReturn(Optional.empty());
        assertNull(service.resolve());

        when(flagRepository.findByName(AppIconCampaignService.FLAG_NAME)).thenReturn(Optional.of(flag));
        when(roleStateRepository.findFirstByFlagAndRole(flag, UserRoles.USER)).thenReturn(Optional.of(
                FeatureFlagRoleState.builder().flag(flag).role(UserRoles.USER).state(FeatureFlagState.DISABLED).build()));
        assertNull(service.resolve());
        verify(campaignRepository, never()).findByEnabledTrue();
    }

    @Test
    void publicIconFailureIsMarkedFailed() {
        when(flagRepository.findByName(AppIconCampaignService.FLAG_NAME)).thenThrow(new IllegalStateException("db"));

        AppIconCampaignService.PublicIcon icon = service.publicIcon();
        assertTrue(icon.failed());
        assertNull(icon.value());
    }

    @Test
    void createRejectsBadKeyOrderAndOverlap() {
        AppIconCampaignWriteRequest badKey = write("DEFAULT", true, NOW, NOW.plusDays(1));
        assertEquals("İkon anahtarı yalnız NOVRUZ veya NEW_YEAR olabilir",
                assertThrows(IllegalArgumentException.class, () -> service.create(badKey, "admin")).getMessage());

        AppIconCampaignWriteRequest backwards = write("NOVRUZ", true, NOW.plusDays(1), NOW);
        assertEquals("Bitiş başlangıçtan sonra olmalı",
                assertThrows(IllegalArgumentException.class, () -> service.create(backwards, "admin")).getMessage());

        when(campaignRepository.findByEnabledTrue()).thenReturn(List.of(
                campaign(1L, AppIconKey.NOVRUZ, NOW, NOW.plusDays(7), true)));
        AppIconCampaignWriteRequest overlap = write("NEW_YEAR", true, NOW.plusDays(3), NOW.plusDays(8));
        assertEquals("Açık kampanyaların saatleri çakışamaz",
                assertThrows(IllegalArgumentException.class, () -> service.create(overlap, "admin")).getMessage());
        verify(lock, org.mockito.Mockito.atLeastOnce()).lockWrites();
    }

    @Test
    void adjacentWindowsDoNotOverlap() {
        assertFalse(AppIconCampaignService.overlaps(NOW, NOW.plusDays(7), NOW.plusDays(7), NOW.plusDays(10)));
        assertTrue(AppIconCampaignService.overlaps(NOW, NOW.plusDays(7), NOW.plusDays(6), NOW.plusDays(8)));
    }

    @Test
    void disabledCreateSkipsOverlapCheck() {
        when(campaignRepository.save(any())).thenAnswer(inv -> {
            AppIconCampaign row = inv.getArgument(0);
            row.setId(4L);
            return row;
        });
        when(auditRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var saved = service.create(write("NOVRUZ", false, NOW, NOW.plusDays(2)), "admin");
        assertFalse(saved.isEnabled());
        verify(campaignRepository, never()).findByEnabledTrue();
    }

    private AppIconCampaignService serviceAt(OffsetDateTime when) {
        return new AppIconCampaignService(
                campaignRepository, auditRepository, flagRepository, roleStateRepository, lock,
                Clock.fixed(when.toInstant(), MaintenanceClock.BAKU));
    }

    private void flagOn() {
        when(flagRepository.findByName(AppIconCampaignService.FLAG_NAME)).thenReturn(Optional.of(flag));
        when(roleStateRepository.findFirstByFlagAndRole(flag, UserRoles.USER)).thenReturn(Optional.of(
                FeatureFlagRoleState.builder().flag(flag).role(UserRoles.USER).state(FeatureFlagState.ENABLED).build()));
    }

    private static AppIconCampaign campaign(Long id, AppIconKey key, OffsetDateTime start, OffsetDateTime end,
                                            boolean enabled) {
        return AppIconCampaign.builder()
                .id(id)
                .iconKey(key)
                .startsAt(start)
                .endsAt(end)
                .enabled(enabled)
                .createdAt(NOW)
                .updatedAt(NOW)
                .build();
    }

    private static AppIconCampaignWriteRequest write(String key, boolean enabled,
                                                     OffsetDateTime start, OffsetDateTime end) {
        AppIconCampaignWriteRequest request = new AppIconCampaignWriteRequest();
        request.setIconKey(key);
        request.setEnabled(enabled);
        request.setStartsAt(MaintenanceClock.iso(start));
        request.setEndsAt(MaintenanceClock.iso(end));
        return request;
    }
}

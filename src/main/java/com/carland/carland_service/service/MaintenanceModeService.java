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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.OffsetDateTime;

/**
 * tr: Bakım anahtarı. Okuma bellekten, en fazla 10 sn. Redis yok. Yazan tek yer update; commit sonrası bellek silinir.
 * en: Maintenance switch. Reads stay in memory for at most 10 seconds. No Redis. update is the only writer; memory is dropped after commit.
 */
@Slf4j
@Service
public class MaintenanceModeService {

    public static final String FLAG_NAME = "MAINTENANCE_MODE";
    public static final String TITLE_AZ = "Texniki işlər aparılır";
    public static final String TITLE_EN = "Technical work in progress";
    public static final String MESSAGE_AZ = "Tətbiq qısa müddətə əlçatan deyil. Tezliklə qayıdacağıq.";
    public static final String MESSAGE_EN = "The app is briefly unavailable. We'll be back soon.";

    private static final int TITLE_MAX = 120;
    private static final int MESSAGE_MAX = 500;
    private static final long CACHE_MS = 10_000;

    private final AppMaintenanceRepository repository;
    private final FeatureFlagAuditRepository auditRepository;
    private final Object lock = new Object();
    private volatile Snapshot cached;

    public MaintenanceModeService(AppMaintenanceRepository repository,
                                  FeatureFlagAuditRepository auditRepository) {
        this.repository = repository;
        this.auditRepository = auditRepository;
    }

    public record Gate(boolean blocking, String message, String expectedEndAt, long retryAfterSeconds) {
    }

    public AppStatusResponse publicStatus(String acceptLanguage) {
        Snapshot snap = snapshot();
        if (!snap.enabled) {
            return AppStatusResponse.builder()
                    .maintenance(false)
                    .title(null)
                    .message(null)
                    .expectedEndAt(null)
                    .build();
        }
        String lang = MaintenanceClock.language(acceptLanguage);
        return AppStatusResponse.builder()
                .maintenance(true)
                .title(title(snap, lang))
                .message(message(snap, lang))
                .expectedEndAt(MaintenanceClock.iso(snap.expectedEndAt))
                .build();
    }

    public Gate gate(String acceptLanguage) {
        Snapshot snap;
        try {
            snap = snapshot();
        } catch (RuntimeException ex) {
            log.warn("maintenance read failed: {}", ex.toString());
            snap = cached != null ? cached : Snapshot.off();
        }
        if (!snap.enabled) {
            return new Gate(false, null, null, 0);
        }
        String lang = MaintenanceClock.language(acceptLanguage);
        return new Gate(true, message(snap, lang), MaintenanceClock.iso(snap.expectedEndAt),
                MaintenanceClock.retryAfter(snap.expectedEndAt, Instant.now()));
    }

    public MaintenanceAdminResponse admin() {
        return toAdmin(repository.findFirstByOrderByIdAsc().orElse(null));
    }

    @Transactional
    public MaintenanceAdminResponse update(MaintenanceUpdateRequest request, String actor) {
        return update(request, actor, UserRoles.USER);
    }

    @Transactional
    public MaintenanceAdminResponse update(MaintenanceUpdateRequest request, String actor, UserRoles actorRole) {
        if (request == null || request.getEnabled() == null) {
            throw new IllegalArgumentException("Anahtar gerekli");
        }
        OffsetDateTime end = resolveEnd(request);
        String titleAz = text(request.getTitleAz(), TITLE_AZ, TITLE_MAX, "Başlık (AZ)");
        String titleEn = text(request.getTitleEn(), TITLE_EN, TITLE_MAX, "Başlık (EN)");
        String messageAz = text(request.getMessageAz(), MESSAGE_AZ, MESSAGE_MAX, "Mesaj (AZ)");
        String messageEn = text(request.getMessageEn(), MESSAGE_EN, MESSAGE_MAX, "Mesaj (EN)");

        AppMaintenance row = repository.findFirstByOrderByIdAsc().orElseGet(AppMaintenance::new);
        FeatureFlagState oldState = row.getId() == null
                ? null
                : (row.isEnabled() ? FeatureFlagState.ENABLED : FeatureFlagState.DISABLED);
        row.setEnabled(request.getEnabled());
        row.setTitleAz(titleAz);
        row.setTitleEn(titleEn);
        row.setMessageAz(messageAz);
        row.setMessageEn(messageEn);
        row.setExpectedEndAt(end);
        row.setUpdatedAt(OffsetDateTime.now());
        AppMaintenance saved = repository.save(row);
        FeatureFlagState newState = saved.isEnabled() ? FeatureFlagState.ENABLED : FeatureFlagState.DISABLED;
        auditRepository.save(audit(actor, actorRole, oldState, newState));
        runAfterCommit(this::evict);
        return toAdmin(saved);
    }

    private Snapshot snapshot() {
        Snapshot snap = cached;
        if (snap != null && !snap.stale()) {
            return snap;
        }
        synchronized (lock) {
            snap = cached;
            if (snap != null && !snap.stale()) {
                return snap;
            }
            snap = Snapshot.of(repository.findFirstByOrderByIdAsc().orElse(null));
            cached = snap;
            return snap;
        }
    }

    private void evict() {
        cached = null;
    }

    private static MaintenanceAdminResponse toAdmin(AppMaintenance row) {
        if (row == null) {
            return MaintenanceAdminResponse.builder()
                    .enabled(false)
                    .titleAz(TITLE_AZ)
                    .titleEn(TITLE_EN)
                    .messageAz(MESSAGE_AZ)
                    .messageEn(MESSAGE_EN)
                    .expectedEndAt(null)
                    .endDate("")
                    .endTime("")
                    .build();
        }
        return MaintenanceAdminResponse.builder()
                .enabled(row.isEnabled())
                .titleAz(blankTo(row.getTitleAz(), TITLE_AZ))
                .titleEn(blankTo(row.getTitleEn(), TITLE_EN))
                .messageAz(blankTo(row.getMessageAz(), MESSAGE_AZ))
                .messageEn(blankTo(row.getMessageEn(), MESSAGE_EN))
                .expectedEndAt(MaintenanceClock.iso(row.getExpectedEndAt()))
                .endDate(MaintenanceClock.date(row.getExpectedEndAt()))
                .endTime(MaintenanceClock.clock(row.getExpectedEndAt()))
                .build();
    }

    private static OffsetDateTime resolveEnd(MaintenanceUpdateRequest request) {
        String date = blank(request.getEndDate());
        String time = blank(request.getEndTime());
        if (date != null || time != null) {
            if (date == null || time == null) {
                throw new IllegalArgumentException("Bitiş günü ve saat birlikte girilir");
            }
            return MaintenanceClock.baku(date, time);
        }
        return MaintenanceClock.parse(request.getExpectedEndAt());
    }

    private static String text(String value, String fallback, int max, String label) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            return fallback;
        }
        if (trimmed.length() > max) {
            throw new IllegalArgumentException(label + " en fazla " + max + " karakter");
        }
        return trimmed;
    }

    private static String title(Snapshot snap, String lang) {
        return "en".equals(lang) ? blankTo(snap.titleEn, TITLE_EN) : blankTo(snap.titleAz, TITLE_AZ);
    }

    private static String message(Snapshot snap, String lang) {
        return "en".equals(lang) ? blankTo(snap.messageEn, MESSAGE_EN) : blankTo(snap.messageAz, MESSAGE_AZ);
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String blank(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static FeatureFlagAudit audit(String actor, UserRoles actorRole,
                                          FeatureFlagState oldState, FeatureFlagState newState) {
        UserRoles role = actorRole == null || actorRole == UserRoles.HEAD_ADMIN
                ? UserRoles.USER
                : actorRole;
        return FeatureFlagAudit.builder()
                .createdAt(java.time.LocalDateTime.now())
                .flagName(FLAG_NAME)
                .actor(actor == null || actor.isBlank() ? "unknown" : actor)
                .httpMethod("PUT")
                .pathPattern(FLAG_NAME)
                .role(role)
                .oldState(oldState)
                .newState(newState)
                .appVersion("n/a")
                .build();
    }

    private static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private static final class Snapshot {
        private final boolean enabled;
        private final String titleAz;
        private final String titleEn;
        private final String messageAz;
        private final String messageEn;
        private final OffsetDateTime expectedEndAt;
        private final long loadedAtMs;

        private Snapshot(boolean enabled, String titleAz, String titleEn, String messageAz, String messageEn,
                         OffsetDateTime expectedEndAt, long loadedAtMs) {
            this.enabled = enabled;
            this.titleAz = titleAz;
            this.titleEn = titleEn;
            this.messageAz = messageAz;
            this.messageEn = messageEn;
            this.expectedEndAt = expectedEndAt;
            this.loadedAtMs = loadedAtMs;
        }

        static Snapshot off() {
            return new Snapshot(false, null, null, null, null, null, System.currentTimeMillis());
        }

        static Snapshot of(AppMaintenance row) {
            if (row == null || !row.isEnabled()) {
                return off();
            }
            return new Snapshot(true, row.getTitleAz(), row.getTitleEn(), row.getMessageAz(), row.getMessageEn(),
                    row.getExpectedEndAt(), System.currentTimeMillis());
        }

        boolean stale() {
            return System.currentTimeMillis() - loadedAtMs >= CACHE_MS;
        }
    }
}

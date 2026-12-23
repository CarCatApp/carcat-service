package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.AppIconCampaignWriteRequest;
import com.carland.carland_service.dto.response.AppIconCampaignAdminResponse;
import com.carland.carland_service.dto.response.AppIconPublicResponse;
import com.carland.carland_service.entity.AppIconCampaign;
import com.carland.carland_service.entity.AppIconCampaignAudit;
import com.carland.carland_service.entity.FeatureFlag;
import com.carland.carland_service.entity.FeatureFlagRoleState;
import com.carland.carland_service.enums.AppIconKey;
import com.carland.carland_service.enums.FeatureFlagState;
import com.carland.carland_service.enums.UserRoles;
import com.carland.carland_service.repository.AppIconCampaignAuditRepository;
import com.carland.carland_service.repository.AppIconCampaignRepository;
import com.carland.carland_service.repository.FeatureFlagRepository;
import com.carland.carland_service.repository.FeatureFlagRoleStateRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * tr: İkon kampanyası. Public okuma bellekten, en fazla 10 sn. Yazı kilidi çakışmayı keser.
 *     APP_ICON USER satırı ENABLED değilse public cevap null. Sürüm bakılmaz.
 * en: Icon campaign. Public reads stay in memory for at most 10 seconds. The write lock stops overlap.
 *     Public answer is null unless the APP_ICON USER row is ENABLED. App version is not checked.
 */
@Slf4j
@Service
public class AppIconCampaignService {

    public static final String FLAG_NAME = "APP_ICON";
    static final Duration LOOKAHEAD = Duration.ofDays(7);
    private static final long CACHE_MS = 10_000;

    private final AppIconCampaignRepository campaignRepository;
    private final AppIconCampaignAuditRepository auditRepository;
    private final FeatureFlagRepository flagRepository;
    private final FeatureFlagRoleStateRepository roleStateRepository;
    private final AppIconCampaignLock lock;
    private final Clock clock;
    private final Object cacheLock = new Object();
    private volatile Snapshot cached;

    @Autowired
    public AppIconCampaignService(AppIconCampaignRepository campaignRepository,
                                  AppIconCampaignAuditRepository auditRepository,
                                  FeatureFlagRepository flagRepository,
                                  FeatureFlagRoleStateRepository roleStateRepository,
                                  AppIconCampaignLock lock) {
        this(campaignRepository, auditRepository, flagRepository, roleStateRepository, lock,
                Clock.system(MaintenanceClock.BAKU));
    }

    AppIconCampaignService(AppIconCampaignRepository campaignRepository,
                           AppIconCampaignAuditRepository auditRepository,
                           FeatureFlagRepository flagRepository,
                           FeatureFlagRoleStateRepository roleStateRepository,
                           AppIconCampaignLock lock,
                           Clock clock) {
        this.campaignRepository = campaignRepository;
        this.auditRepository = auditRepository;
        this.flagRepository = flagRepository;
        this.roleStateRepository = roleStateRepository;
        this.lock = lock;
        this.clock = clock;
    }

    public record PublicIcon(boolean failed, AppIconPublicResponse value) {
        public static PublicIcon ok(AppIconPublicResponse value) {
            return new PublicIcon(false, value);
        }

        public static PublicIcon fail() {
            return new PublicIcon(true, null);
        }
    }

    public PublicIcon publicIcon() {
        try {
            return PublicIcon.ok(resolve());
        } catch (RuntimeException ex) {
            log.warn("app icon read failed: {}", ex.toString());
            return PublicIcon.fail();
        }
    }

    public List<AppIconCampaignAdminResponse> list() {
        return campaignRepository.findAllByOrderByStartsAtAscIdAsc().stream()
                .map(this::toAdmin)
                .toList();
    }

    @Transactional
    public AppIconCampaignAdminResponse create(AppIconCampaignWriteRequest request, String actor) {
        Parsed parsed = parse(request, true);
        lock.lockWrites();
        if (parsed.enabled) {
            assertNoOverlap(null, parsed.startsAt, parsed.endsAt);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        AppIconCampaign saved = campaignRepository.save(AppIconCampaign.builder()
                .iconKey(parsed.iconKey)
                .startsAt(parsed.startsAt)
                .endsAt(parsed.endsAt)
                .enabled(parsed.enabled)
                .createdAt(now)
                .updatedAt(now)
                .build());
        audit(actor, "CREATE", saved.getId(), null, snapshot(saved));
        runAfterCommit(this::evict);
        return toAdmin(saved);
    }

    @Transactional
    public AppIconCampaignAdminResponse update(Long id, AppIconCampaignWriteRequest request, String actor) {
        if (id == null) {
            throw new IllegalArgumentException("Kampanya gerekli");
        }
        Parsed parsed = parse(request, false);
        lock.lockWrites();
        AppIconCampaign row = campaignRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Kampanya bulunamadı"));
        String before = snapshot(row);
        if (parsed.enabled) {
            assertNoOverlap(row.getId(), parsed.startsAt, parsed.endsAt);
        }
        row.setIconKey(parsed.iconKey);
        row.setStartsAt(parsed.startsAt);
        row.setEndsAt(parsed.endsAt);
        row.setEnabled(parsed.enabled);
        row.setUpdatedAt(OffsetDateTime.now(clock));
        AppIconCampaign saved = campaignRepository.save(row);
        audit(actor, parsed.enabled ? "UPDATE" : "DISABLE", saved.getId(), before, snapshot(saved));
        runAfterCommit(this::evict);
        return toAdmin(saved);
    }

    AppIconPublicResponse resolve() {
        if (!flagEnabled()) {
            return null;
        }
        Instant now = clock.instant();
        Instant horizon = now.plus(LOOKAHEAD);
        AppIconCampaign active = null;
        AppIconCampaign upcoming = null;
        for (AppIconCampaign row : enabledSnapshot()) {
            Instant start = row.getStartsAt().toInstant();
            Instant end = row.getEndsAt().toInstant();
            if (!now.isBefore(start) && now.isBefore(end)) {
                if (active == null || start.isBefore(active.getStartsAt().toInstant())) {
                    active = row;
                }
                continue;
            }
            if (start.isAfter(now) && !start.isAfter(horizon)) {
                if (upcoming == null || start.isBefore(upcoming.getStartsAt().toInstant())) {
                    upcoming = row;
                }
            }
        }
        AppIconCampaign chosen = active != null ? active : upcoming;
        return chosen == null ? null : toPublic(chosen);
    }

    static boolean overlaps(OffsetDateTime startA, OffsetDateTime endA,
                            OffsetDateTime startB, OffsetDateTime endB) {
        return startA.toInstant().isBefore(endB.toInstant())
                && startB.toInstant().isBefore(endA.toInstant());
    }

    private boolean flagEnabled() {
        FeatureFlag flag = flagRepository.findByName(FLAG_NAME).orElse(null);
        if (flag == null || flag.getDeletedAt() != null) {
            return false;
        }
        FeatureFlagRoleState row = roleStateRepository.findFirstByFlagAndRole(flag, UserRoles.USER).orElse(null);
        return row != null && row.getState() == FeatureFlagState.ENABLED;
    }

    private List<AppIconCampaign> enabledSnapshot() {
        Snapshot snap = cached;
        if (snap != null && !snap.stale()) {
            return snap.rows;
        }
        synchronized (cacheLock) {
            snap = cached;
            if (snap != null && !snap.stale()) {
                return snap.rows;
            }
            snap = new Snapshot(List.copyOf(campaignRepository.findByEnabledTrue()), System.currentTimeMillis());
            cached = snap;
            return snap.rows;
        }
    }

    private void assertNoOverlap(Long selfId, OffsetDateTime start, OffsetDateTime end) {
        for (AppIconCampaign other : campaignRepository.findByEnabledTrue()) {
            if (selfId != null && selfId.equals(other.getId())) {
                continue;
            }
            if (overlaps(start, end, other.getStartsAt(), other.getEndsAt())) {
                throw new IllegalArgumentException("Açık kampanyaların saatleri çakışamaz");
            }
        }
    }

    private Parsed parse(AppIconCampaignWriteRequest request, boolean creating) {
        if (request == null) {
            throw new IllegalArgumentException("Kampanya gerekli");
        }
        AppIconKey key = AppIconKey.parse(request.getIconKey());
        boolean enabled = request.getEnabled() == null ? creating : request.getEnabled();
        OffsetDateTime start = resolveInstant(request.getStartDate(), request.getStartTime(), request.getStartsAt(), "Başlangıç");
        OffsetDateTime end = resolveInstant(request.getEndDate(), request.getEndTime(), request.getEndsAt(), "Bitiş");
        if (start == null || end == null) {
            throw new IllegalArgumentException("Başlangıç ve bitiş gerekli");
        }
        if (!end.toInstant().isAfter(start.toInstant())) {
            throw new IllegalArgumentException("Bitiş başlangıçtan sonra olmalı");
        }
        return new Parsed(key, start, end, enabled);
    }

    private static OffsetDateTime resolveInstant(String date, String time, String iso, String label) {
        String day = blank(date);
        String clock = blank(time);
        if (day != null || clock != null) {
            if (day == null || clock == null) {
                throw new IllegalArgumentException(label + " için gün ve saat birlikte girilir");
            }
            try {
                return MaintenanceClock.baku(day, clock);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(label + " günü veya saati geçersiz");
            }
        }
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return MaintenanceClock.parse(iso);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(label + " saati geçersiz");
        }
    }

    private AppIconCampaignAdminResponse toAdmin(AppIconCampaign row) {
        return AppIconCampaignAdminResponse.builder()
                .id(row.getId())
                .iconKey(row.getIconKey().name())
                .enabled(row.isEnabled())
                .startsAt(MaintenanceClock.iso(row.getStartsAt()))
                .endsAt(MaintenanceClock.iso(row.getEndsAt()))
                .startDate(MaintenanceClock.date(row.getStartsAt()))
                .startTime(MaintenanceClock.clock(row.getStartsAt()))
                .endDate(MaintenanceClock.date(row.getEndsAt()))
                .endTime(MaintenanceClock.clock(row.getEndsAt()))
                .build();
    }

    private static AppIconPublicResponse toPublic(AppIconCampaign row) {
        return AppIconPublicResponse.builder()
                .key(row.getIconKey().name())
                .startsAt(MaintenanceClock.iso(row.getStartsAt()))
                .endsAt(MaintenanceClock.iso(row.getEndsAt()))
                .build();
    }

    private void audit(String actor, String action, Long campaignId, String oldValue, String newValue) {
        auditRepository.save(AppIconCampaignAudit.builder()
                .campaignId(campaignId)
                .actor(actor == null || actor.isBlank() ? "unknown" : actor)
                .action(action)
                .oldValue(oldValue)
                .newValue(newValue)
                .createdAt(OffsetDateTime.now(clock))
                .build());
    }

    private static String snapshot(AppIconCampaign row) {
        return row.getIconKey().name()
                + " " + MaintenanceClock.iso(row.getStartsAt())
                + " → " + MaintenanceClock.iso(row.getEndsAt())
                + " enabled=" + row.isEnabled();
    }

    private void evict() {
        cached = null;
    }

    private static String blank(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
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

    private record Parsed(AppIconKey iconKey, OffsetDateTime startsAt, OffsetDateTime endsAt, boolean enabled) {
    }

    private static final class Snapshot {
        private final List<AppIconCampaign> rows;
        private final long loadedAtMs;

        private Snapshot(List<AppIconCampaign> rows, long loadedAtMs) {
            this.rows = rows;
            this.loadedAtMs = loadedAtMs;
        }

        boolean stale() {
            return System.currentTimeMillis() - loadedAtMs >= CACHE_MS;
        }
    }
}

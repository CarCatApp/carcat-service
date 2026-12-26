package com.carland.carland_service.service;

import com.carland.carland_service.entity.PanelAudit;
import com.carland.carland_service.repository.PanelAuditRepository;
import com.carland.carland_service.security.AdminSection;
import com.carland.carland_service.util.AdminDateFormats;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * tr: Admin panel audit yazısı ve listesi. Redis yok.
 * en: Admin-panel audit write and list. No Redis.
 */
@Service
@RequiredArgsConstructor
public class PanelAuditService {

    public static final String AUTH = "auth";
    public static final String PERMISSIONS = "permissions";

    private final PanelAuditRepository audits;

    @Transactional
    public void record(String actor, String action, String sectionKey, String target, String oldValue, String newValue) {
        audits.save(PanelAudit.builder()
                .createdAt(LocalDateTime.now())
                .actor(clip(blankToUnknown(actor), 160))
                .action(clip(action == null ? "İşlem" : action, 80))
                .sectionKey(clip(sectionKey == null ? AUTH : sectionKey, 64))
                .target(clip(target, 200))
                .oldValue(clip(oldValue, 500))
                .newValue(clip(newValue, 500))
                .build());
    }

    @Transactional(readOnly = true)
    public Page<AuditRow> list(String actor, String sectionKey, LocalDate from, LocalDate to, int page, int size) {
        int safePage = Math.max(page, 1) - 1;
        int safeSize = size < 1 ? 20 : Math.min(size, 100);
        return audits.findAll(spec(actor, sectionKey, from, to),
                        PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "id")))
                .map(this::toRow);
    }

    public List<Map<String, String>> sectionOptions() {
        List<Map<String, String>> options = new ArrayList<>();
        options.add(option(AUTH, "Giriş"));
        options.add(option(PERMISSIONS, "Permissions"));
        for (AdminSection section : AdminSection.switchable()) {
            options.add(option(section.getKey(), section.getLabel()));
        }
        return options;
    }

    public static String sectionLabel(String key) {
        if (AUTH.equals(key)) {
            return "Giriş";
        }
        if (PERMISSIONS.equals(key)) {
            return "Permissions";
        }
        for (AdminSection section : AdminSection.values()) {
            if (section.getKey().equals(key)) {
                return section.getLabel();
            }
        }
        return key == null ? "—" : key;
    }

    private Specification<PanelAudit> spec(String actor, String sectionKey, LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            List<Predicate> parts = new ArrayList<>();
            if (actor != null && !actor.isBlank()) {
                parts.add(cb.like(cb.lower(root.get("actor")), "%" + actor.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (sectionKey != null && !sectionKey.isBlank() && !"all".equals(sectionKey)) {
                parts.add(cb.equal(root.get("sectionKey"), sectionKey.trim()));
            }
            if (from != null) {
                parts.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from.atStartOfDay().minusHours(4)));
            }
            if (to != null) {
                parts.add(cb.lessThan(root.get("createdAt"), to.plusDays(1).atStartOfDay().minusHours(4)));
            }
            return cb.and(parts.toArray(Predicate[]::new));
        };
    }

    private AuditRow toRow(PanelAudit row) {
        return new AuditRow(
                AdminDateFormats.formatBakuLong(row.getCreatedAt()),
                row.getActor(),
                row.getAction(),
                sectionLabel(row.getSectionKey()),
                blank(row.getTarget()),
                change(row.getOldValue(), row.getNewValue())
        );
    }

    private static String change(String oldValue, String newValue) {
        boolean oldBlank = oldValue == null || oldValue.isBlank();
        boolean newBlank = newValue == null || newValue.isBlank();
        if (oldBlank && newBlank) {
            return "—";
        }
        if (oldBlank) {
            return newValue;
        }
        if (newBlank) {
            return oldValue;
        }
        return oldValue + " → " + newValue;
    }

    private static Map<String, String> option(String key, String label) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("key", key);
        row.put("label", label);
        return row;
    }

    private static String blankToUnknown(String actor) {
        if (actor == null || actor.isBlank()) {
            return "unknown";
        }
        return actor.trim();
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    public record AuditRow(String when, String actor, String action, String section, String target, String change) {
    }
}

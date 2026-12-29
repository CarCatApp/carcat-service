package com.carland.carland_service.repository;

import com.carland.carland_service.entity.CascoRequest;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * tr: Admin kasko siyahısı. Telefon və VIN içində axtarılır, status tam uyğundur.
 * en: Admin casco list. Phone and VIN are contains searches; status is exact.
 */
public final class CascoRequestSpec {

    private CascoRequestSpec() {
    }

    public static Specification<CascoRequest> filters(String phone, String vin, String status) {
        return (root, query, cb) -> {
            List<Predicate> parts = new ArrayList<>();
            String phoneNeedle = needle(phone);
            if (phoneNeedle != null) {
                parts.add(cb.like(
                        cb.lower(cb.coalesce(root.get("customerPhone"), "")),
                        "%" + phoneNeedle.toLowerCase(Locale.ROOT) + "%"));
            }
            String vinNeedle = needle(vin);
            if (vinNeedle != null) {
                parts.add(cb.like(
                        cb.upper(cb.coalesce(root.get("vin"), "")),
                        "%" + vinNeedle.toUpperCase(Locale.ROOT) + "%"));
            }
            String statusNeedle = needle(status);
            if (statusNeedle != null) {
                parts.add(cb.equal(root.get("status"), statusNeedle.toUpperCase(Locale.ROOT)));
            }
            return parts.isEmpty() ? cb.conjunction() : cb.and(parts.toArray(Predicate[]::new));
        };
    }

    private static String needle(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

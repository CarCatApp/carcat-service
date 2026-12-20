package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.AdminBranchOption;
import com.carland.carland_service.dto.booking.AdminPartnerBranches;
import com.carland.carland_service.repository.CarSpec;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * tr: Super admin liste filtreleri. Partner paneliyle aynı durum kümeleri. Boş filial = hepsi.
 * en: Super-admin list filters. Same status sets as the partner panel. An empty branch list is everything.
 */
public final class AdminOpsFilters {

    public static final int PAGE_SIZE = 20;
    public static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    public static final List<Long> SQL_NONE = List.of(-1L);

    private static final List<String> CONFIRMED = List.of("confirmed", "auto_accepted", "accepted");
    private static final List<String> REJECTED = List.of("rejected", "canceled", "cancelled", "no_show");
    private static final List<String> BOARD = List.of(
            "pending", "confirmed", "auto_accepted", "accepted", "processing",
            "rejected", "canceled", "cancelled", "completed", "no_show");

    private AdminOpsFilters() {
    }

    public static List<Long> ids(Collection<Long> many) {
        if (many == null || many.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> out = new LinkedHashSet<>();
        for (Long id : many) {
            if (id != null) {
                out.add(id);
            }
        }
        return List.copyOf(out);
    }

    /** tr: Sorgu IN () olmasın. Boş seçim -1 ve all=1. en: Keep IN () off the SQL. Empty selection is -1 and all=1. */
    public static List<Long> sqlIds(List<Long> ids) {
        return ids == null || ids.isEmpty() ? SQL_NONE : ids;
    }

    public static int sqlAll(List<Long> ids) {
        return ids == null || ids.isEmpty() ? 1 : 0;
    }

    public static String statusKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return "pending";
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "pending", "confirmed", "processing", "completed", "rejected", "hidden", "all" -> key;
            default -> "pending";
        };
    }

    public static boolean hiddenList(String statusKey) {
        return "hidden".equals(statusKey);
    }

    public static List<String> statuses(String statusKey) {
        return switch (statusKey) {
            case "confirmed" -> CONFIRMED;
            case "rejected" -> REJECTED;
            case "processing" -> List.of("processing");
            case "completed" -> List.of("completed");
            case "all", "hidden" -> BOARD;
            default -> List.of("pending");
        };
    }

    public static String serviceKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return "all";
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "routine", "repair", "all" -> key;
            default -> "all";
        };
    }

    public static LocalDate dayOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    public static LocalDate dayOrToday(String raw) {
        LocalDate parsed = dayOrNull(raw);
        return parsed == null ? LocalDate.now(BAKU) : parsed;
    }

    public static String likeNeedle(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "")
                .replace("%", "")
                .replace("_", "");
    }

    public static String phoneNeedle(String raw) {
        return likeNeedle(raw).replace("-", "").replace(" ", "");
    }

    public static String plateNeedle(String raw) {
        String key = CarSpec.plateNeedle(raw);
        return key == null ? "" : key;
    }

    public static String text(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? "" : trimmed;
    }

    /**
     * tr: URL'de yalnız partner varsa o partnerin kutuları işaretli görünsün.
     * en: A partner-only URL checks that partner's boxes.
     */
    public static List<Long> checkedBranchIds(List<AdminPartnerBranches> partners, List<Long> branchIds, List<Long> partnerIds) {
        LinkedHashSet<Long> out = new LinkedHashSet<>();
        if (branchIds != null) {
            out.addAll(branchIds);
        }
        if (partnerIds != null && !partnerIds.isEmpty() && partners != null) {
            Set<Long> wanted = Set.copyOf(partnerIds);
            for (AdminPartnerBranches partner : partners) {
                if (partner.getId() == null || !wanted.contains(partner.getId()) || partner.getBranches() == null) {
                    continue;
                }
                for (AdminBranchOption branch : partner.getBranches()) {
                    if (branch.getId() != null) {
                        out.add(branch.getId());
                    }
                }
            }
        }
        return List.copyOf(out);
    }

    public static String selectedLabel(List<AdminPartnerBranches> partners, List<Long> checked) {
        if (checked == null || checked.isEmpty()) {
            return "Bütün filiallar";
        }
        List<String> names = new ArrayList<>();
        Set<Long> wanted = Set.copyOf(checked);
        if (partners != null) {
            for (AdminPartnerBranches partner : partners) {
                if (partner.getBranches() == null) {
                    continue;
                }
                for (AdminBranchOption branch : partner.getBranches()) {
                    if (branch.getId() != null && wanted.contains(branch.getId())) {
                        names.add(branch.getName() == null || branch.getName().isBlank() ? "—" : branch.getName());
                    }
                }
            }
        }
        if (names.size() == 1) {
            return names.get(0);
        }
        int count = names.isEmpty() ? checked.size() : names.size();
        return count + " filial";
    }
}

package com.carland.carland_service.security;

import java.util.Arrays;
import java.util.List;

/**
 * tr: Sol menü başlıkları. Yeni değer permissions listesine kendiliğinden düşer; kayıt yoksa yardımcıya kapalıdır.
 * en: Left-nav sections. A new value shows up on Permissions by itself; with no row it stays closed for helpers.
 */
public enum AdminSection {

    CARS("cars", "Cars", "/admin/cars", false, "/admin/cars", "/admin/partners"),
    USERS("users", "Users", "/admin/users", false, "/admin/users"),
    CLIENT_EVENTS("client-events", "Xətalar", "/admin/client-events", false, "/admin/client-events"),
    FEEDBACKS("feedbacks", "Feedbacks", "/admin/feedbacks", false, "/admin/feedbacks"),
    CASCO("casco", "Kasko", "/admin/casco-requests", false, "/admin/casco-requests"),
    BOOKING_FEEDBACK("booking-feedback", "Booking feedback", "/admin/booking-feedback", false, "/admin/booking-feedback"),
    IDDA("idda", "IDDA", "/admin/idda", false, "/admin/idda"),
    IDDA_BALANCE("idda-balance", "iddaBalanceInfo", "/admin/idda-balance", false, "/admin/idda-balance"),
    FEATURE_FLAGS("feature-flags", "Feature Flags", "/admin/feature-flags", false,
            "/admin/feature-flags", "/admin/available-endpoints", "/admin/endpoints"),
    AUDIT("audit", "Audit", "/admin/audit", false, "/admin/audit"),
    ANNOUNCEMENTS("app-announcements", "Duyurular", "/admin/app-announcements", false, "/admin/app-announcements"),
    MAINTENANCE("maintenance", "Bakım", "/admin/maintenance", false, "/admin/maintenance"),
    APP_ICONS("app-icons", "Uygulama ikonu", "/admin/app-icons", false, "/admin/app-icons"),
    PUSH("push", "Push", "/admin/push-notifications", false, "/admin/push-notifications"),
    REMIND("remind", "Remind notifications", "/admin/remind-notifications", false, "/admin/remind-notifications"),
    BOOKING("booking", "Booking", "/admin/booking-partners", false, "/admin/booking-partners"),
    OPS_BOOKINGS("ops-bookings", "Bookings", "/admin/ops/bookings", false, "/admin/ops/bookings"),
    OPS_CHAT("ops-chat", "Chat", "/admin/ops/chat", false, "/admin/ops/chat"),
    BRANCH_CHAT_CATALOG("branch-chat-catalog", "Branch chat message catalogs", "/admin/branch-chat-catalog", false,
            "/admin/branch-chat-catalog"),
    OPS_ARRIVALS("ops-arrivals", "Arrivals", "/admin/ops/arrivals", false, "/admin/ops/arrivals"),
    OPS_SLOTS("ops-slots", "Slots", "/admin/ops/slots", false, "/admin/ops/slots"),
    NOTES("notes", "Notes", "/admin/booking-notes", false, "/admin/booking-notes"),
    COMMISSIONS("commissions", "Komissiyalar", "/admin/commissions", false, "/admin/commissions"),
    BRAND_LOGOS("brand-logos", "Car brand logos", "/admin/brand-logos", false, "/admin/brand-logos"),
    ICONS("icons", "Icons", "/admin/percentage-photos", false, "/admin/percentage-photos"),
    CATEGORIES("categories", "Categories", "/admin/service-categories", false, "/admin/service-categories"),
    BEHAVIORS("behaviors", "Behaviors", "/admin/service-behaviors", false, "/admin/service-behaviors"),
    OFFERED("offered", "Paket içi xidmətlər", "/admin/offered-services", false, "/admin/offered-services"),
    INDIVIDUAL("individual", "Individual", "/admin/individual-services", false, "/admin/individual-services"),
    MOST_SELECTED("most-selected", "Most selected", "/admin/most-selected", false, "/admin/most-selected"),
    FUEL("fuel", "Aralıqlar", "/admin/fuel-intervals", false, "/admin/fuel-intervals"),
    BRAND_MODELS("brand-models", "Brand & models", "/admin/brand-models", false, "/admin/brand-models"),
    BANNERS("banners", "banner", "/admin/banners", false, "/admin/banners"),
    PROMOS("promos", "promo code", "/admin/promos", false, "/admin/promos"),
    COLOR_SORT("color-sort", "color sort", "/admin/color-sort", false, "/admin/color-sort"),
    PERMISSIONS("permissions", "Permissions", "/admin/permissions", true, "/admin/permissions");

    private static final List<AdminSection> SWITCHABLE = Arrays.stream(values())
            .filter(section -> !section.ownerOnly)
            .toList();

    private final String key;
    private final String label;
    private final String home;
    private final boolean ownerOnly;
    private final List<String> prefixes;

    AdminSection(String key, String label, String home, boolean ownerOnly, String... prefixes) {
        this.key = key;
        this.label = label;
        this.home = home;
        this.ownerOnly = ownerOnly;
        this.prefixes = List.of(prefixes);
    }

    public String getKey() {
        return key;
    }

    public String getLabel() {
        return label;
    }

    public String getHome() {
        return home;
    }

    public boolean isOwnerOnly() {
        return ownerOnly;
    }

    public static List<AdminSection> switchable() {
        return SWITCHABLE;
    }

    public static AdminSection match(String rawPath) {
        String path = normalize(rawPath);
        if (path == null) {
            return null;
        }
        AdminSection best = null;
        int bestLen = -1;
        for (AdminSection section : values()) {
            for (String prefix : section.prefixes) {
                if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                    if (prefix.length() > bestLen) {
                        best = section;
                        bestLen = prefix.length();
                    }
                }
            }
        }
        return best;
    }

    public static String normalize(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            return null;
        }
        String path = rawPath;
        int semi = path.indexOf(';');
        if (semi >= 0) {
            path = path.substring(0, semi);
        }
        if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    public static final class SwitchRow {
        private final String key;
        private final String label;
        private final boolean open;

        public SwitchRow(String key, String label, boolean open) {
            this.key = key;
            this.label = label;
            this.open = open;
        }

        public String getKey() {
            return key;
        }

        public String getLabel() {
            return label;
        }

        public boolean isOpen() {
            return open;
        }
    }

    public static List<SwitchRow> rows(java.util.Set<String> open) {
        return switchable().stream()
                .map(section -> new SwitchRow(section.key, section.label, open != null && open.contains(section.key)))
                .toList();
    }
}

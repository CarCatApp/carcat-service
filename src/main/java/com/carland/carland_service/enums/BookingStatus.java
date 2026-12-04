package com.carland.carland_service.enums;

import java.util.List;

/**
 * tr: Owner-app booking satır durumu.
 * en: Owner-app booking row status.
 */
public enum BookingStatus {
    PENDING,
    /** Staff accepted an approval booking. */
    CONFIRMED,
    /** Instant slot: no staff click; auto-accepted on create. */
    AUTO_ACCEPTED,
    REJECTED,
    CANCELLED,
    COMPLETED,
    /** Customer did not arrive. Does not occupy a place. */
    NO_SHOW;

    public String apiValue() {
        return name().toLowerCase();
    }

    /** Accepted bookings occupy a place. Pending requests do not. */
    public static List<String> occupyingCapacity() {
        return List.of(CONFIRMED.apiValue(), AUTO_ACCEPTED.apiValue());
    }

    /**
     * tr: Aynı araba bu range'i tekrar alamaz. Reject, iptal, completed ve no-show serbest bırakır.
     * en: The same car cannot take this range again. Reject, cancel, completed and no-show release it.
     */
    public static List<String> holdingCarOnRange() {
        return List.of(PENDING.apiValue(), CONFIRMED.apiValue(), AUTO_ACCEPTED.apiValue());
    }

    /**
     * tr: Owner + staff chat açıq mı? Təsdiq gözləyən və xidmətə hazır (confirmed / auto_accepted).
     * en: Is owner + staff chat writable? Pending and ready-for-service (confirmed / auto_accepted).
     */
    public static boolean allowsChat(String status) {
        if (status == null || status.isBlank()) {
            return false;
        }
        String value = status.trim().toLowerCase();
        return PENDING.apiValue().equals(value)
                || CONFIRMED.apiValue().equals(value)
                || AUTO_ACCEPTED.apiValue().equals(value)
                || "accepted".equals(value);
    }
}

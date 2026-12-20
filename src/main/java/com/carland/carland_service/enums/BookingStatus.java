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
    /** Car is in the workshop. Staff starts this by hand. */
    PROCESSING,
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
        return List.of(CONFIRMED.apiValue(), AUTO_ACCEPTED.apiValue(), PROCESSING.apiValue());
    }

    /** Ready bookings that still get an arrival reminder. A car already in the workshop does not. */
    public static List<String> readyForReminder() {
        return List.of(CONFIRMED.apiValue(), AUTO_ACCEPTED.apiValue());
    }

    /**
     * tr: Aynı araba bu range'i tekrar alamaz. Reject, iptal, completed ve no-show serbest bırakır.
     * en: The same car cannot take this range again. Reject, cancel, completed and no-show release it.
     */
    public static List<String> holdingCarOnRange() {
        return List.of(PENDING.apiValue(), CONFIRMED.apiValue(), AUTO_ACCEPTED.apiValue(), PROCESSING.apiValue());
    }

    /**
     * tr: Yazışma her durumda açıqdır. Reject, iptal, completed və no-show da daxil.
     * en: Chat stays writable for every booking status, including reject, cancel, completed and no-show.
     */
    public static boolean allowsChat(String status) {
        return true;
    }
}

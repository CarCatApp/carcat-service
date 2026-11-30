package com.carland.carland_service.enums;

/**
 * tr: Booking feedback görünürlüğü. sent tamamlanınca, seen ekran açılınca,
 *     rejected X, submitted puan gönderilince.
 * en: Booking feedback visibility. sent on complete, seen when the screen opens,
 *     rejected on X, submitted when the score is sent.
 */
public enum BookingFeedbackVisibility {
    SENT,
    SEEN,
    REJECTED,
    SUBMITTED;

    public String apiValue() {
        return name().toLowerCase();
    }

    public static boolean is(String status, BookingFeedbackVisibility expected) {
        return expected != null && expected.apiValue().equals(status);
    }
}

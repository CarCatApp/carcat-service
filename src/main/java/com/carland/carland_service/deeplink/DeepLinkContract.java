package com.carland.carland_service.deeplink;

/**
 * tr: Push / in-app list deep-link contract v1 (CDK-143). FCM data ve list JSON field adları.
 * en: Push / in-app list deep-link contract v1 (CDK-143). FCM data and list JSON field names.
 */
public final class DeepLinkContract {

    private DeepLinkContract() {
    }

    /** FE router flag — admin / {@code GET /feature-flags/me} key. */
    public static final String FLAG_DEEP_LINK_ROUTER = "DEEP_LINK_ROUTER";

    /** BE send flags (CDK-139). Admin create path UPPER_SNAKE. */
    public static final String FLAG_PUSH_MAINTENANCE_REMINDERS = "PUSH_MAINTENANCE_REMINDERS";
    public static final String FLAG_PUSH_MILEAGE_REMINDERS = "PUSH_MILEAGE_REMINDERS";

    public static final String V1 = "1";

    public static final String SCREEN_HOME = "HOME";
    public static final String SCREEN_BOOKING_CREATE = "BOOKING_CREATE";
    public static final String SCREEN_MILEAGE_UPDATE = "MILEAGE_UPDATE";
    public static final String SCREEN_BOOKING_DETAIL = "BOOKING_DETAIL";
    public static final String SCREEN_CAR_SERVICES = "CAR_SERVICES";

    public static final String TYPE_MILEAGE_UPDATE = "MILEAGE_UPDATE";
    public static final String TYPE_MAINTENANCE_DUE_SOON = "MAINTENANCE_DUE_SOON";
    public static final String TYPE_MAINTENANCE_DUE = "MAINTENANCE_DUE";

    public static String idString(Long id) {
        return id == null ? null : Long.toString(id);
    }
}

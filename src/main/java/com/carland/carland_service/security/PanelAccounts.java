package com.carland.carland_service.security;

/**
 * tr: Admin panel hesap rolleri. Süper admin PANEL_ADMIN, yardımcı HELPER_USER.
 * en: Admin-panel account roles. Super admin is PANEL_ADMIN; helper is HELPER_USER.
 */
public final class PanelAccounts {

    public static final String ROLE_ADMIN = "PANEL_ADMIN";
    public static final String ROLE_HELPER = "HELPER_USER";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String OTP_PENDING = "PENDING";
    public static final String OTP_USED = "USED";
    public static final String OTP_EXPIRED = "EXPIRED";
    public static final int MIN_PASSWORD = 8;
    public static final int OTP_MINUTES = 10;
    public static final int OTP_MAX_ATTEMPTS = 3;

    private PanelAccounts() {
    }
}

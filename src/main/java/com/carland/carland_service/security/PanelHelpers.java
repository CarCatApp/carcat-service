package com.carland.carland_service.security;

/**
 * tr: Panel yardımcı hesabı. Müşteri users satırına yazılmaz; partner staff gibi ayrı kayıttır.
 * en: Panel helper account. Not written onto the customer users row; a separate record, like partner staff.
 */
public final class PanelHelpers {

    public static final String ROLE = PanelAccounts.ROLE_HELPER;
    public static final String STATUS_ACTIVE = PanelAccounts.STATUS_ACTIVE;

    private PanelHelpers() {
    }
}

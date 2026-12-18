package com.carland.carland_service.security;

/**
 * tr: Panel yardımcı hesabı. Müşteri users satırına yazılmaz; partner staff gibi ayrı kayıttır.
 * en: Panel helper account. Not written onto the customer users row; a separate record, like partner staff.
 */
public final class PanelHelpers {

    public static final String PHONE = "+994702151506";
    public static final String ROLE = "HELPER_USER";
    public static final String STATUS_ACTIVE = "ACTIVE";

    private PanelHelpers() {
    }
}

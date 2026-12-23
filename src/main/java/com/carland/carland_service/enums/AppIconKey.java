package com.carland.carland_service.enums;

/**
 * tr: Kampanya ikon anahtarı. DEFAULT burada yoktur; kampanya yokken uygulamanın kendi ikonudur.
 * en: Campaign icon key. DEFAULT is not listed; with no campaign the app keeps its own icon.
 */
public enum AppIconKey {
    NOVRUZ,
    NEW_YEAR;

    public static AppIconKey parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("İkon anahtarı gerekli");
        }
        try {
            return AppIconKey.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("İkon anahtarı yalnız NOVRUZ veya NEW_YEAR olabilir");
        }
    }
}

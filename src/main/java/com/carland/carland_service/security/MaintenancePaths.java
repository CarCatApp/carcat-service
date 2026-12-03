package com.carland.carland_service.security;

/**
 * tr: Bakım açıkken yalnız mobil /api istekleri kapanır. Durum ucu, admin, webhook ve sağlık açık kalır.
 * en: While maintenance is on, only mobile /api calls are blocked. Status, admin, webhooks and health stay open.
 */
public final class MaintenancePaths {

    private static final String GATEWAY_PREFIX = "/server-carland";

    private MaintenancePaths() {
    }

    public static boolean isPublicStatus(String raw) {
        String path = normalize(raw);
        return "/api/v1/public/app-status".equals(path) || "/public/app-status".equals(path);
    }

    public static boolean blockedWhenOn(String raw) {
        String path = normalize(raw);
        if (isPublicStatus(path)) {
            return false;
        }
        return path.startsWith("/api/");
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "/";
        }
        String path = raw.trim();
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        if (path.startsWith(GATEWAY_PREFIX + "/")) {
            path = path.substring(GATEWAY_PREFIX.length());
        } else if (GATEWAY_PREFIX.equals(path)) {
            path = "/";
        }
        if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (path.isEmpty()) {
            return "/";
        }
        return path.startsWith("/") ? path : "/" + path;
    }
}

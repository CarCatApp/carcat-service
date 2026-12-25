package com.carland.carland_service.security;

import java.util.Set;

/**
 * tr: Yardımcı admin kapalı başlığa menüden, doğrudan linkten ve API'den giremez. Süper admin serbesttir.
 * en: A helper admin cannot open a closed section from the menu, a direct link, or the API. The super admin is free.
 */
public final class AdminSectionGate {

    private AdminSectionGate() {
    }

    public static boolean allowed(boolean panelUser, boolean owner, String rawPath, Set<String> openKeys) {
        String path = AdminSection.normalize(rawPath);
        if (path == null || isOpenPath(path)) {
            return true;
        }
        if (!panelUser || owner) {
            return true;
        }
        if ("/admin/closed".equals(path) || "/admin/password".equals(path)) {
            return true;
        }
        AdminSection section = AdminSection.match(path);
        if (section == null || section.isOwnerOnly()) {
            return false;
        }
        return openKeys != null && openKeys.contains(section.getKey());
    }

    public static boolean isOpenPath(String path) {
        if (path == null) {
            return true;
        }
        if ("/admin".equals(path) || "/admin/login".equals(path) || "/admin/logout".equals(path)
                || "/admin/forgot".equals(path) || path.startsWith("/admin/forgot/")) {
            return true;
        }
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        return dot > slash && slash >= 0;
    }

    public static String landing(Set<String> openKeys) {
        if (openKeys != null) {
            for (AdminSection section : AdminSection.switchable()) {
                if (openKeys.contains(section.getKey())) {
                    return section.getHome();
                }
            }
        }
        return "/admin/closed";
    }
}

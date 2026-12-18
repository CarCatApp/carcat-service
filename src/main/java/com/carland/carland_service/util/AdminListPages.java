package com.carland.carland_service.util;

import com.carland.carland_service.service.AdminOpsFilters;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;

/**
 * tr: Liste sayfası ve paylaşılabilir query. page ve cleared linkte tekrarlanmaz.
 * en: List window and a shareable query. page and cleared are not repeated on the links.
 */
public final class AdminListPages {

    private AdminListPages() {
    }

    public static String filterQuery(HttpServletRequest request) {
        String raw = request == null ? null : request.getQueryString();
        if (raw == null || raw.isBlank()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (String part : raw.split("&")) {
            if (part.isBlank() || part.startsWith("page=") || part.startsWith("cleared=")) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append('&');
            }
            out.append(part);
        }
        return out.toString();
    }

    public static void window(Model model, long total, int page, String path, String filterQuery) {
        int size = AdminOpsFilters.PAGE_SIZE;
        int totalPages = total <= 0 ? 1 : (int) ((total + size - 1) / size);
        int current = Math.max(page, 1);
        int windowStart = Math.max(1, current - 2);
        int windowEnd = Math.min(totalPages, current + 2);
        if (windowStart > windowEnd) {
            windowStart = windowEnd;
        }
        String query = filterQuery == null ? "" : filterQuery;
        model.addAttribute("currentPage", current);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("windowStart", windowStart);
        model.addAttribute("windowEnd", windowEnd);
        model.addAttribute("listPath", path);
        model.addAttribute("hrefPrefix", query.isBlank() ? path + "?" : path + "?" + query + "&");
    }
}

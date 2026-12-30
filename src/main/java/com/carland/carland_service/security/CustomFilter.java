package com.carland.carland_service.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import com.carland.carland_service.digitalhistory.DigitalHistoryPaths;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * tr: Tüm isteklerde çalışan güvenlik filtresidir; webhook ve public path'leri (Swagger, admin UI, legal vb.)
 *     JWT kontrolünden muaf tutar, diğer isteklerde Authorization: Bearer header'ı yoksa 401 döner.
 *     Gerçek JWT doğrulaması Kong gateway'de yapılır, burada sadece header varlığı kontrol edilir.
 * en: Security filter running on every request; exempts webhook and public paths (Swagger, admin UI, legal etc.)
 *     from the JWT check and returns 401 when the Authorization: Bearer header is missing on other requests.
 *     Actual JWT validation happens at the Kong gateway; only header presence is checked here.
 */
@Component
@RequiredArgsConstructor
public class CustomFilter extends OncePerRequestFilter {

    private final BusinessAccessClaims businessAccessClaims;

    /**
     * tr: İstek path'ine bakar: webhook ve public path'leri doğrudan geçirir, korumalı path'lerde Bearer token
     *     yoksa 401 JSON hatası yazar, varsa SecurityContext'e basit bir authentication koyup zinciri devam ettirir.
     * en: Inspects the request path: lets webhook and public paths through, writes a 401 JSON error when a
     *     protected path has no Bearer token, otherwise puts a simple authentication into the SecurityContext
     *     and continues the chain.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();

        System.out.println("========== REQUEST ==========");
        System.out.println("URI: " + path);
        System.out.println("Context: " + request.getContextPath());
        System.out.println("Servlet: " + request.getServletPath());
        if (path.startsWith("/webhook/partner/")) {
            filterChain.doFilter(request, response);
            return;
        }

        if (path.startsWith("/webhook/")) {
            filterChain.doFilter(request, response);
            return;
        }

        if (path.startsWith("/api/v1/internal/booking/")) {
            filterChain.doFilter(request, response);
            return;
        }

        if (path.startsWith("/api/v1/internal/promo/") || path.contains("/api/v1/internal/promo/")) {
            filterChain.doFilter(request, response);
            return;
        }

        if (isClientEventOpen(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        if (path.startsWith("/partner")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isPublic =
                path.contains("/swagger-ui")
                        || path.contains("/v3/api-docs")
                        || path.contains("/swagger-resources")
                        || path.contains("/webjars/")
                        || path.equals("/swagger-custom.js")
                        || path.equals("/swagger-auth-config")
                        || path.startsWith("/legal/")
                        ||        path.equals("/admin")
                        || path.startsWith("/admin/")
                        || path.contains("/test/hyper")
                        || path.startsWith("/auth/")
                        || path.contains("/test/get")
                        || path.startsWith("/api/v1/user/customer-cars")
                        || path.equals("/api/v1/group/by/get/brand/list/with/models")
                        || isAppAnnouncementActive(path)
                        || isBannerList(path)
                        || isPublicPromoFlag(path)
                        || isAppStatus(path)
                        || isMostSelectedName(path)
                        || isGuestDeviceToken(path)
                        || DigitalHistoryPaths.isPdf(path)
                        || DigitalHistoryPaths.isVerify(path);

        if (isPublic) {
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"JWT token required\"}");
            return;
        }

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken("user", null, List.of());

        SecurityContextHolder.getContext().setAuthentication(authentication);

        if (isBusinessApi(path)) {
            String businessUserId = businessAccessClaims.businessUserId(request);
            if (businessUserId == null) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"JWT token required\"}");
                return;
            }
            filterChain.doFilter(new BusinessUserIdRequest(request, businessUserId), response);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static boolean isBusinessApi(String path) {
        return path != null && (path.startsWith("/api/v1/business/") || path.contains("/api/v1/business/"));
    }

    /**
     * tr: Cold start duyurusu. Bearer yok veya bozuk olsa da 401 yazılmaz.
     * en: Cold-start announcements. A missing or broken Bearer must not become 401.
     */
    private static boolean isAppAnnouncementActive(String path) {
        return "/api/v1/app-announcements/active".equals(path)
                || (path != null && path.endsWith("/api/v1/app-announcements/active"));
    }

    /**
     * tr: Mobil banner listesi. Bearer yoksa da 401 yazılmaz.
     * en: Mobile banner list. A missing Bearer must not become 401.
     */
    /**
     * tr: Giriş öncesi promo kutusu. Bearer yoksa da 401 yazılmaz.
     * en: Pre-login promo field. A missing Bearer must not become 401.
     */
    private static boolean isPublicPromoFlag(String path) {
        return "/api/v1/feature-flags/public/promo".equals(path)
                || (path != null && path.endsWith("/api/v1/feature-flags/public/promo"));
    }

    /**
     * tr: PIN öncesi bakım durumu. Bearer yoksa da 401 yazılmaz.
     * en: Pre-PIN maintenance status. A missing Bearer must not become 401.
     */
    private static boolean isAppStatus(String path) {
        return MaintenancePaths.isPublicStatus(path);
    }

    /**
     * tr: Most selected bölüm adı. Bearer yoksa da 401 yazılmaz.
     * en: Most selected section name. A missing Bearer must not become 401.
     */
    private static boolean isMostSelectedName(String path) {
        return "/api/v1/public/most-selected-name".equals(path)
                || (path != null && path.endsWith("/api/v1/public/most-selected-name"));
    }

    private static boolean isBannerList(String path) {
        if (path == null) {
            return false;
        }
        if ("/api/v1/banners".equals(path) || path.endsWith("/api/v1/banners")) {
            return true;
        }
        return path.matches(".*/api/v1/banners/\\d+");
    }

    /**
     * tr: Login öncesi FCM token. Bearer yoksa da 401 yazılmaz. Mevcut userId bağı silinmez.
     * en: Pre-login FCM token. A missing Bearer must not become 401. An existing userId binding is kept.
     */
    private static boolean isGuestDeviceToken(String path) {
        return "/api/v1/device-tokens/guest".equals(path)
                || (path != null && path.endsWith("/api/v1/device-tokens/guest"));
    }

    /**
     * tr: Mobil ingest auth-suzdur. Anonimləşdirmə JWT yox, X-Internal-Token ilə yoxlanır.
     * en: Mobile ingest has no auth. Anonymize is checked with X-Internal-Token, not a JWT.
     */
    private static boolean isClientEventOpen(String path) {
        if (path == null) {
            return false;
        }
        return "/api/v1/client-events".equals(path)
                || path.endsWith("/api/v1/client-events")
                || path.startsWith("/api/v1/internal/client-events/")
                || path.contains("/api/v1/internal/client-events/");
    }
}

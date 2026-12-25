package com.carland.carland_service.security;

import com.carland.carland_service.entity.AdminSectionGrant;
import com.carland.carland_service.entity.PanelAccount;
import com.carland.carland_service.enums.UserRoles;
import com.carland.carland_service.repository.AdminSectionGrantRepository;
import com.carland.carland_service.repository.PanelAccountRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * tr: Admin panel JWT cookie. Giriş e-posta + şifredir. Süper admin PANEL_ADMIN, yardımcı HELPER_USER.
 * en: Admin-panel JWT cookie. Login is email + password. Super admin is PANEL_ADMIN; helper is HELPER_USER.
 */
@Component
@RequiredArgsConstructor
public class AdminAccessService {

    private final PanelAccountRepository panelAccountRepository;
    private final AdminSectionGrantRepository adminSectionGrantRepository;

    public static final String COOKIE = "ADMIN_ACCESS";

    @Value("${access.token.secret-key}")
    private String accessTokenSecretKey;

    /** Must match carland_auth carland.admin.panel-token-seconds. */
    @Value("${carland.admin.panel-token-seconds:21600}")
    private int panelTokenSeconds;

    @Value("${carland.issuer.key:carland}")
    private String issuerKey;

    public void writeCookie(HttpServletResponse response, String accessToken) {
        Cookie cookie = new Cookie(COOKIE, accessToken);
        cookie.setHttpOnly(true);
        cookie.setPath("/admin");
        cookie.setMaxAge(panelTokenSeconds);
        response.addCookie(cookie);
    }

    public void clearCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(COOKIE, "");
        cookie.setPath("/admin");
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }

    public enum Status {
        MISSING,
        INVALID,
        FORBIDDEN,
        OK
    }

    public Status inspect(HttpServletRequest request) {
        String token = readToken(request);
        if (token == null || token.isBlank()) {
            return Status.MISSING;
        }
        Claims claims = parse(token);
        if (claims == null) {
            return Status.INVALID;
        }
        if (accountAllowed(claims)) {
            return Status.OK;
        }
        return Status.FORBIDDEN;
    }

    public boolean isOwner(HttpServletRequest request) {
        Claims claims = parse(readToken(request));
        return claims != null && inspect(request) == Status.OK && isAdminRole(claims);
    }

    public boolean isHelper(HttpServletRequest request) {
        return inspect(request) == Status.OK && !isOwner(request);
    }

    public boolean isPanelAdmin(HttpServletRequest request) {
        return inspect(request) == Status.OK;
    }

    public String issueToken(PanelAccount account) {
        String name = account.getName() == null ? "" : account.getName();
        return Jwts.builder()
                .subject(account.getEmail())
                .claim("userId", account.getId())
                .claim("role", account.getRole())
                .claim("name", name)
                .claim("surname", "")
                .claim("mustChangePassword", false)
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(panelTokenSeconds)))
                .signWith(signKey())
                .issuer(issuerKey)
                .compact();
    }

    public Set<String> openSectionKeys() {
        Set<String> open = new HashSet<>();
        for (AdminSectionGrant grant : adminSectionGrantRepository.findAll()) {
            if (grant.isEnabled() && grant.getSectionKey() != null) {
                open.add(grant.getSectionKey());
            }
        }
        return open;
    }

    public String landingPath() {
        return AdminSectionGate.landing(openSectionKeys());
    }

    public String actor(HttpServletRequest request) {
        Claims claims = parse(readToken(request));
        if (claims == null || claims.getSubject() == null || claims.getSubject().isBlank()) {
            return "unknown";
        }
        return claims.getSubject();
    }

    /**
     * tr: Panel JWT rolü. feature_flag_audit check sadece USER|BOSS|PARTNER_ADMIN|BRANCH_ADMIN kabul eder;
     *     HEAD_ADMIN, PANEL_ADMIN veya bilinmeyen → USER (panel audit'lerinde de aynı).
     * en: Panel JWT role. feature_flag_audit check allows only USER|BOSS|PARTNER_ADMIN|BRANCH_ADMIN;
     *     HEAD_ADMIN, PANEL_ADMIN or unknown → USER (same as other panel audits).
     */
    public UserRoles auditRole(HttpServletRequest request) {
        Claims claims = parse(readToken(request));
        if (claims == null) {
            return UserRoles.USER;
        }
        Object raw = claims.get("role");
        if (raw == null) {
            return UserRoles.USER;
        }
        String value = String.valueOf(raw).trim().toUpperCase(Locale.ROOT);
        try {
            UserRoles role = UserRoles.valueOf(value);
            if (role == UserRoles.HEAD_ADMIN) {
                return UserRoles.USER;
            }
            return role;
        } catch (IllegalArgumentException ex) {
            return UserRoles.USER;
        }
    }

    /**
     * Bearer first (Swagger/Postman), then ADMIN_ACCESS cookie (HTML panel).
     * Cookie array being null must not skip the Authorization header.
     */
    private String readToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String bearer = header.substring(7).trim();
            if (!bearer.isEmpty()) {
                return bearer;
            }
        }
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (COOKIE.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    private boolean accountAllowed(Claims claims) {
        String email = claims.getSubject();
        Object raw = claims.get("role");
        if (email == null || email.isBlank() || raw == null) {
            return false;
        }
        String role = String.valueOf(raw).trim();
        if (!PanelAccounts.ROLE_ADMIN.equalsIgnoreCase(role)
                && !PanelAccounts.ROLE_HELPER.equalsIgnoreCase(role)) {
            return false;
        }
        return panelAccountRepository.findByEmailIgnoreCase(email.trim().toLowerCase(Locale.ROOT))
                .filter(row -> PanelAccounts.STATUS_ACTIVE.equalsIgnoreCase(row.getStatus()))
                .filter(row -> role.equalsIgnoreCase(row.getRole()))
                .isPresent();
    }

    private static boolean isAdminRole(Claims claims) {
        Object raw = claims.get("role");
        return raw != null && PanelAccounts.ROLE_ADMIN.equalsIgnoreCase(String.valueOf(raw).trim());
    }

    private SecretKey signKey() {
        return Keys.hmacShaKeyFor(accessTokenSecretKey.getBytes(StandardCharsets.UTF_8));
    }

    private Claims parse(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return Jwts.parser().verifyWith(signKey()).build().parseSignedClaims(token).getPayload();
        } catch (Exception ex) {
            return null;
        }
    }
}

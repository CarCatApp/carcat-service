package com.carland.carland_service.security;

import com.carland.carland_service.enums.UserRoles;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * tr: Admin panel JWT cookie (auth access token) okur/yazar; yalnız panel telefonunu kabul eder.
 * en: Reads/writes the admin-panel JWT cookie; accepts only the panel phone.
 */
@Component
public class AdminAccessService {

    public static final String COOKIE = "ADMIN_ACCESS";

    @Value("${carland.admin.panel-phone}")
    private String panelPhone;

    @Value("${access.token.secret-key}")
    private String accessTokenSecretKey;

    /** Must match carland_auth carland.admin.panel-token-seconds. */
    @Value("${carland.admin.panel-token-seconds:21600}")
    private int panelTokenSeconds;

    public String getPanelPhone() {
        return panelPhone;
    }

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
        String phone = claims.getSubject();
        if (panelPhone.equals(phone)) {
            return Status.OK;
        }
        return Status.FORBIDDEN;
    }

    public boolean isPanelAdmin(HttpServletRequest request) {
        return inspect(request) == Status.OK;
    }

    public String actor(HttpServletRequest request) {
        Claims claims = parse(readToken(request));
        if (claims == null) {
            return "unknown";
        }
        return claims.getSubject();
    }

    /**
     * tr: Panel JWT rolü. feature_flag_audit check sadece USER|BOSS|PARTNER_ADMIN|BRANCH_ADMIN kabul eder;
     *     HEAD_ADMIN veya bilinmeyen → USER (panel audit'lerinde de aynı).
     * en: Panel JWT role. feature_flag_audit check allows only USER|BOSS|PARTNER_ADMIN|BRANCH_ADMIN;
     *     HEAD_ADMIN or unknown → USER (same as other panel audits).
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
        String value = String.valueOf(raw).trim().toUpperCase();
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

    private Claims parse(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            SecretKey key = Keys.hmacShaKeyFor(accessTokenSecretKey.getBytes(StandardCharsets.UTF_8));
            return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        } catch (Exception ex) {
            return null;
        }
    }
}

package com.carland.carland_service.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

@Component
public class BusinessAccessClaims {

    public static final String HEADER = "X-Business-User-Id";

    @Value("${access.token.secret-key}")
    private String accessTokenSecretKey;

    public String businessUserId(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        String token = header.substring(7).trim();
        if (token.isEmpty()) {
            return null;
        }
        try {
            SecretKey key = Keys.hmacShaKeyFor(accessTokenSecretKey.getBytes(StandardCharsets.UTF_8));
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            if (!"BUSINESS".equals(claims.get("role", String.class))) {
                return null;
            }
            Object raw = claims.get(HEADER);
            if (raw instanceof Number number) {
                return Long.toString(number.longValue());
            }
            if (raw == null) {
                return null;
            }
            String text = raw.toString().trim();
            if (text.isEmpty()) {
                return null;
            }
            return Long.toString(Long.parseLong(text));
        } catch (Exception ex) {
            return null;
        }
    }
}

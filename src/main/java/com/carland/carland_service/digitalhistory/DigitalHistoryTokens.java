package com.carland.carland_service.digitalhistory;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;

/**
 * tr: Dijital geçmiş paylaşım JWT'si. Access token ile aynı sır ve aynı {@code iss}.
 *     İçinde {@code userId} ve {@code role} yoktur.
 *     Süre 100 yıldır ({@code digital-history.share-seconds}). Süresiz sayılır.
 * en: Digital history share JWT. Same secret and {@code iss} as the access token.
 *     It carries no {@code userId} and no {@code role}.
 *     Lifetime is 100 years ({@code digital-history.share-seconds}). Treated as permanent.
 */
@Component
public class DigitalHistoryTokens {

    public static final String PURPOSE = "DIGITAL_HISTORY";

    /** tr: 100 × 365 gün. Artık gün yok. / en: 100 × 365 days. Leap days are not added. */
    public static final long SHARE_SECONDS = 100L * 365 * 24 * 60 * 60;

    private final SecretKey key;
    private final String issuer;
    private final long shareSeconds;
    private final Clock clock;

    @Autowired
    public DigitalHistoryTokens(
            @Value("${access.token.secret-key}") String secret,
            @Value("${carland.issuer.key}") String issuer,
            @Value("${digital-history.share-seconds:" + SHARE_SECONDS + "}") long shareSeconds) {
        this(secret, issuer, shareSeconds, Clock.systemUTC());
    }

    DigitalHistoryTokens(String secret, String issuer, long shareSeconds, Clock clock) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
        this.shareSeconds = shareSeconds;
        this.clock = clock;
    }

    public long shareSeconds() {
        return shareSeconds;
    }

    public String sign(long issueId) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject("digital-history")
                .claim("purpose", PURPOSE)
                .claim("issueId", issueId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(shareSeconds)))
                .issuer(issuer)
                .signWith(key)
                .compact();
    }

    public long parseIssueId(String token) {
        if (token == null || token.isBlank() || token.length() > 4000) {
            throw DigitalHistoryTokenException.invalid();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(issuer)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token.trim())
                    .getPayload();
            Object raw = claims.get("issueId");
            String purpose = claims.get("purpose", String.class);
            if (!PURPOSE.equals(purpose) || !(raw instanceof Number number) || number.longValue() <= 0) {
                throw DigitalHistoryTokenException.invalid();
            }
            return number.longValue();
        } catch (ExpiredJwtException ex) {
            throw DigitalHistoryTokenException.expired();
        } catch (DigitalHistoryTokenException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw DigitalHistoryTokenException.invalid();
        }
    }
}

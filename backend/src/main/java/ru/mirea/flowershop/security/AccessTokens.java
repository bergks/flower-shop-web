package ru.mirea.flowershop.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

@Component
public class AccessTokens {
    public static final Duration LIFETIME = Duration.ofMinutes(15);
    private final SecretKey key;
    private final JwtParser parser;
    private final String issuer;
    private final Clock clock;

    public AccessTokens(@Value("${app.jwt.secret-base64}") String secret,
                        @Value("${app.jwt.issuer}") String issuer, Clock clock) {
        try {
            byte[] decoded = Base64.getDecoder().decode(secret);
            if (decoded.length < 32) {
                throw new IllegalArgumentException();
            }
            key = Keys.hmacShaKeyFor(decoded);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("JWT_SECRET_BASE64 must encode at least 32 random bytes");
        }
        this.issuer = issuer;
        this.clock = clock;
        this.parser = Jwts.parser().verifyWith(key).requireIssuer(issuer)
                .clock(() -> Date.from(clock.instant())).build();
    }

    public String issue(UUID userId, UUID sessionId) {
        Instant now = clock.instant();
        return Jwts.builder().issuer(issuer).subject(userId.toString())
                .id(UUID.randomUUID().toString()).claim("sid", sessionId.toString())
                .issuedAt(Date.from(now)).expiration(Date.from(now.plus(LIFETIME)))
                .signWith(key, Jwts.SIG.HS256).compact();
    }

    public Identity read(String token) {
        var claims = parser.parseSignedClaims(token).getPayload();
        String subject = claims.getSubject();
        String session = claims.get("sid", String.class);
        if (subject == null || session == null || claims.getExpiration() == null) {
            throw new IllegalArgumentException("Required JWT claims missing");
        }
        return new Identity(UUID.fromString(subject), UUID.fromString(session));
    }

    public record Identity(UUID userId, UUID sessionId) {}
}

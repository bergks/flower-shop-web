package ru.mirea.flowershop;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import ru.mirea.flowershop.security.AccessTokens;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccessTokensTest {
    @Test
    void checksSignatureIssuerAndExpiry() {
        var instant = Instant.parse("2026-01-01T00:00:00Z");
        var clock = Clock.fixed(instant, ZoneOffset.UTC);
        String key = key();
        var tokens = new AccessTokens(key, "test-issuer", clock);
        var userId = UUID.randomUUID();
        var sessionId = UUID.randomUUID();
        String token = tokens.issue(userId, sessionId);
        assertThat(tokens.read(token)).isEqualTo(new AccessTokens.Identity(userId, sessionId));
        assertThatThrownBy(() -> new AccessTokens(key(), "test-issuer", clock).read(token))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> new AccessTokens(key, "wrong-issuer", clock).read(token))
                .isInstanceOf(JwtException.class);
        var afterExpiry = Clock.fixed(instant.plusSeconds(901), ZoneOffset.UTC);
        assertThatThrownBy(() -> new AccessTokens(key, "test-issuer", afterExpiry).read(token))
                .isInstanceOf(ExpiredJwtException.class);
        assertThatThrownBy(() -> new AccessTokens("", "test-issuer", clock))
                .isInstanceOf(IllegalStateException.class);
    }

    private static String key() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}

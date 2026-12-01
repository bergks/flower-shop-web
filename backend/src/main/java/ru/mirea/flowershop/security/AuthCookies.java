package ru.mirea.flowershop.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class AuthCookies {
    public static final String REFRESH = "flower_refresh";
    public static final String SWAGGER = "flower_swagger";
    private final boolean secure;

    public AuthCookies(@Value("${app.cookie-secure}") boolean secure) {
        this.secure = secure;
    }

    public ResponseCookie refresh(String value, Duration maxAge) {
        return cookie(REFRESH, value, "/api/auth", maxAge);
    }

    public ResponseCookie swagger(String value, String path, Duration maxAge) {
        return cookie(SWAGGER, value, path, maxAge);
    }

    private ResponseCookie cookie(String name, String value, String path, Duration maxAge) {
        return ResponseCookie.from(name, value).httpOnly(true).secure(secure)
                .sameSite("Strict").path(path).maxAge(maxAge).build();
    }
}

package ru.mirea.flowershop.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.dto.AuthDtos.ChangePassword;
import ru.mirea.flowershop.dto.AuthDtos.CsrfResponse;
import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.dto.AuthDtos.Login;
import ru.mirea.flowershop.dto.AuthDtos.TokenResponse;
import ru.mirea.flowershop.security.AccessTokens;
import ru.mirea.flowershop.security.AuthCookies;
import ru.mirea.flowershop.security.AuthPrincipal;
import ru.mirea.flowershop.service.AuthService;
import ru.mirea.flowershop.service.AuthService.IssuedTokens;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final List<String> SWAGGER_PATHS = List.of("/swagger-ui.html", "/swagger-ui", "/v3/api-docs");
    private final AuthService auth;
    private final AuthCookies cookies;

    public AuthController(AuthService auth, AuthCookies cookies) {
        this.auth = auth;
        this.cookies = cookies;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getHeaderName(), token.getToken());
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody Login request) {
        return tokenResponse(auth.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@CookieValue(name = AuthCookies.REFRESH, required = false) String token) {
        return tokenResponse(auth.refresh(token));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = AuthCookies.REFRESH, required = false) String token) {
        auth.logout(token);
        return clearCookies();
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    public CurrentUser me(@AuthenticationPrincipal AuthPrincipal principal) {
        return principal.user();
    }

    @PostMapping("/change-password")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthPrincipal principal,
                                               @Valid @RequestBody ChangePassword request) {
        auth.changePassword(principal.identity(), request);
        return clearCookies();
    }

    private ResponseEntity<TokenResponse> tokenResponse(IssuedTokens issued) {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, cookies.refresh(issued.refreshToken(), issued.refreshMaxAge()).toString());
        var user = issued.response().user();
        if (!user.mustChangePassword() && user.roles().contains(RoleName.ADMIN)) {
            swaggerCookies(headers, issued.response().accessToken(), AccessTokens.LIFETIME);
        } else {
            swaggerCookies(headers, "", Duration.ZERO);
        }
        return ResponseEntity.ok().headers(headers).body(issued.response());
    }

    private ResponseEntity<Void> clearCookies() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, cookies.refresh("", Duration.ZERO).toString());
        swaggerCookies(headers, "", Duration.ZERO);
        return ResponseEntity.noContent().headers(headers).build();
    }

    private void swaggerCookies(HttpHeaders headers, String value, Duration age) {
        for (String path : SWAGGER_PATHS) {
            headers.add(HttpHeaders.SET_COOKIE, cookies.swagger(value, path, age).toString());
        }
    }
}

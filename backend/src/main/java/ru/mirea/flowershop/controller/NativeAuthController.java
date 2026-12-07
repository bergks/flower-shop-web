package ru.mirea.flowershop.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.dto.AuthDtos.Login;
import ru.mirea.flowershop.service.AuthService;

@RestController
@RequestMapping(path = "/api/auth/native", headers = {"X-Client-Type=NATIVE", "!Cookie"},
        consumes = MediaType.APPLICATION_JSON_VALUE)
public class NativeAuthController {
    private final AuthService auth;

    public NativeAuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public ResponseEntity<Tokens> login(@Valid @RequestBody Login request) {
        return response(auth.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Tokens> refresh(@Valid @RequestBody Refresh request) {
        return response(auth.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody Refresh request) {
        auth.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<Tokens> response(AuthService.IssuedTokens issued) {
        var access = issued.response();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Tokens(access.accessToken(), issued.refreshToken(), access.expiresIn(), access.user()));
    }

    public record Refresh(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String refreshToken) {
        @Override public String toString() { return "Refresh[redacted]"; }
    }

    public record Tokens(String accessToken, String refreshToken, long expiresIn, CurrentUser user) {
        @Override public String toString() { return "Tokens[redacted]"; }
    }
}

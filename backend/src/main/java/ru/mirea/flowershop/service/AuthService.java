package ru.mirea.flowershop.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.RefreshSession;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.domain.UserAccount;
import ru.mirea.flowershop.dto.AuthDtos.ChangePassword;
import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.dto.AuthDtos.Login;
import ru.mirea.flowershop.dto.AuthDtos.TokenResponse;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.repository.RefreshSessionRepository;
import ru.mirea.flowershop.repository.RoleRepository;
import ru.mirea.flowershop.repository.UserAccountRepository;
import ru.mirea.flowershop.security.AccessTokens;
import ru.mirea.flowershop.security.AccessTokens.Identity;
import ru.mirea.flowershop.security.PasswordPolicy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {
    private static final Duration SESSION_LIFETIME = Duration.ofDays(14);
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final int MAX_ATTEMPTS = 5;
    private static final int TOKEN_BYTES = 32;

    private final UserAccountRepository users;
    private final RefreshSessionRepository sessions;
    private final RoleRepository roles;
    private final PasswordEncoder passwords;
    private final AccessTokens accessTokens;
    private final AuditService audit;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    public AuthService(UserAccountRepository users, RefreshSessionRepository sessions, PasswordEncoder passwords,
                       AccessTokens accessTokens, AuditService audit, Clock clock, RoleRepository roles) {
        this.users = users;
        this.sessions = sessions;
        this.roles = roles;
        this.passwords = passwords;
        this.accessTokens = accessTokens;
        this.audit = audit;
        this.clock = clock;
        this.dummyHash = passwords.encode(newRefreshToken());
    }

    @Transactional(noRollbackFor = ApiException.class)
    public IssuedTokens login(Login request) {
        var user = users.lockByEmail(request.email()).orElse(null);
        var now = OffsetDateTime.now(clock);
        boolean valid = matches(request.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !user.isActive()) {
            record(user, "LOGIN_FAILED", "Invalid credentials or inactive account");
            throw invalidCredentials();
        }
        if (user.getLockedUntil() != null) {
            if (user.getLockedUntil().isAfter(now)) {
                record(user, "LOGIN_FAILED", "Login temporarily locked");
                throw invalidCredentials();
            }
            clearLoginFailures(user);
        }
        if (!valid) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= MAX_ATTEMPTS) {
                user.setLockedUntil(now.plus(LOCK_DURATION));
                record(user, "LOGIN_LOCKED", "Five failed login attempts");
            }
            record(user, "LOGIN_FAILED", "Invalid credentials");
            throw invalidCredentials();
        }

        clearLoginFailures(user);
        var session = new RefreshSession();
        session.setUser(user);
        session.setCreatedAt(now);
        session.setExpiresAt(now.plus(SESSION_LIFETIME));
        IssuedTokens result = rotate(session, now);
        record(user, "LOGIN_SUCCEEDED", "Signed in");
        return result;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public IssuedTokens refresh(String token) {
        var session = lockSession(token).orElse(null);
        var now = OffsetDateTime.now(clock);
        if (session == null || session.getRevokedAt() != null || !session.getExpiresAt().isAfter(now)) {
            record(session == null ? null : session.getUser(), "REFRESH_FAILED", "Invalid or expired refresh session");
            throw ApiException.unauthorized("INVALID_REFRESH", "Invalid or expired refresh session");
        }
        var user = session.getUser();
        if (!user.isActive()) {
            sessions.revokeAll(user.getId(), now);
            record(user, "REFRESH_FAILED", "Inactive account");
            throw ApiException.unauthorized("INVALID_REFRESH", "Invalid or expired refresh session");
        }

        var result = rotate(session, now);
        record(user, "TOKEN_REFRESHED", "Refresh token rotated");
        return result;
    }

    @Transactional
    public void logout(String token) {
        lockSession(token).filter(session -> session.getRevokedAt() == null).ifPresent(session -> {
            session.setRevokedAt(OffsetDateTime.now(clock));
            record(session.getUser(), "LOGOUT", "Session revoked");
        });
    }

    @Transactional(readOnly = true)
    public Optional<CurrentUser> authenticate(Identity identity) {
        return activeSession(identity).map(RefreshSession::getUser).filter(UserAccount::isActive)
                .map(CurrentUser::from);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void changePassword(Identity identity, ChangePassword request) {
        var user = users.lockById(identity.userId()).filter(UserAccount::isActive)
                .orElseThrow(() -> ApiException.unauthorized("INVALID_ACCESS", "Access token is no longer valid"));
        activeSession(identity)
                .orElseThrow(() -> ApiException.unauthorized("INVALID_ACCESS", "Access token is no longer valid"));
        if (!matches(request.currentPassword(), user.getPasswordHash())) {
            record(user, "PASSWORD_CHANGE_FAILED", "Current password did not match");
            throw invalidCredentials();
        }
        validateNewPassword(request.newPassword());
        if (request.newPassword().equals(request.currentPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_UNCHANGED", "Choose a different password");
        }

        user.setPasswordHash(passwords.encode(request.newPassword()));
        user.setMustChangePassword(false);
        clearLoginFailures(user);
        revokeSessions(user.getId());
        record(user, "PASSWORD_CHANGED", "Password changed and all sessions revoked");
    }

    // Internal account disable operation. The caller must enforce ADMIN access.
    @Transactional
    public void disableAccount(UUID userId) {
        lockAccountAdministration();
        var user = users.lockById(userId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        ensureActiveAdministratorRemains(user, false);
        user.setActive(false);
        revokeSessions(userId);
    }

    void lockAccountAdministration() {
        roles.lockByName(RoleName.ADMIN).orElseThrow(() -> new IllegalStateException("ADMIN role is missing"));
    }

    void ensureActiveAdministratorRemains(UserAccount user, boolean remainsActiveAdmin) {
        if (!remainsActiveAdmin && user.isActive()
                && user.getRoles().stream().anyMatch(role -> role.getName() == RoleName.ADMIN)
                && !users.existsByIdNotAndActiveTrueAndRoles_Name(user.getId(), RoleName.ADMIN)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LAST_ACTIVE_ADMIN", "At least one active administrator is required");
        }
    }

    void assignTemporaryPassword(UserAccount user, String password) {
        validateNewPassword(password);
        user.setPasswordHash(passwords.encode(password));
        user.setMustChangePassword(true);
        clearLoginFailures(user);
    }

    void revokeSessions(UUID userId) {
        sessions.revokeAll(userId, OffsetDateTime.now(clock));
    }

    private static void validateNewPassword(String password) {
        if (!PasswordPolicy.accepts(password)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_POLICY",
                    "Password must have at least 12 characters and at most 72 UTF-8 bytes");
        }
    }

    private Optional<RefreshSession> activeSession(Identity identity) {
        return sessions.findByIdAndUserIdAndRevokedAtIsNullAndExpiresAtAfter(
                identity.sessionId(), identity.userId(), OffsetDateTime.now(clock));
    }

    private Optional<RefreshSession> lockSession(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            return Optional.empty();
        }
        String hash = hash(token);
        // All session changes take the account lock before reading or writing a session.
        return sessions.findOwnerByTokenHash(hash).flatMap(users::lockById)
                .flatMap(user -> sessions.findByTokenHash(hash));
    }

    private IssuedTokens rotate(RefreshSession session, OffsetDateTime now) {
        String refreshToken = newRefreshToken();
        session.setTokenHash(hash(refreshToken));
        sessions.save(session);
        var user = CurrentUser.from(session.getUser());
        var response = new TokenResponse(accessTokens.issue(user.id(), session.getId()),
                AccessTokens.LIFETIME.toSeconds(), user);
        String swaggerToken = !user.mustChangePassword() && user.roles().contains(RoleName.ADMIN)
                ? accessTokens.issueForSwagger(user.id(), session.getId()) : null;
        return new IssuedTokens(response, refreshToken, Duration.between(now, session.getExpiresAt()), swaggerToken);
    }

    private boolean matches(String candidate, String hash) {
        return PasswordPolicy.fitsBcrypt(candidate) && passwords.matches(candidate, hash);
    }

    private static void clearLoginFailures(UserAccount user) {
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
    }

    private static ApiException invalidCredentials() {
        return ApiException.unauthorized("INVALID_CREDENTIALS", "Invalid credentials or login unavailable");
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private void record(UserAccount user, String event, String description) {
        audit.record(user, event, "USER_ACCOUNT", user == null ? null : user.getId(), description);
    }

    public record IssuedTokens(TokenResponse response, String refreshToken, Duration refreshMaxAge, String swaggerToken) {
        @Override public String toString() { return "IssuedTokens[redacted]"; }
    }
}

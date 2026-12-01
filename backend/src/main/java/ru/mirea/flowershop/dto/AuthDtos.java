package ru.mirea.flowershop.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.domain.UserAccount;

import java.util.List;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record Login(@NotBlank @Email @Size(max = 150) String email,
                        @NotBlank @Size(max = 72) String password) {
        @Override public String toString() { return "Login[redacted]"; }
    }

    public record ChangePassword(@NotBlank @Size(max = 72) String currentPassword,
                                 @NotBlank @Size(max = 72) String newPassword) {
        @Override public String toString() { return "ChangePassword[redacted]"; }
    }

    public record CurrentUser(UUID id, String email, String fullName, List<RoleName> roles,
                              boolean mustChangePassword) {
        public static CurrentUser from(UserAccount user) {
            var roles = user.getRoles().stream().map(role -> role.getName()).sorted().toList();
            return new CurrentUser(user.getId(), user.getEmail(), user.getFullName(), roles,
                    user.isMustChangePassword());
        }
    }

    public record TokenResponse(String accessToken, long expiresIn, CurrentUser user) {
        @Override public String toString() { return "TokenResponse[redacted]"; }
    }

    public record CsrfResponse(String headerName, String token) {
        @Override public String toString() { return "CsrfResponse[redacted]"; }
    }
}

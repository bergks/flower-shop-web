package ru.mirea.flowershop.android.model;

import java.util.List;
import java.util.UUID;

public final class AuthModels {
    private AuthModels() {}

    public record Login(String email, String password) {
        @Override public String toString() { return "Login[redacted]"; }
    }

    public record Refresh(String refreshToken) {
        @Override public String toString() { return "Refresh[redacted]"; }
    }

    public record ChangePassword(String currentPassword, String newPassword) {
        @Override public String toString() { return "ChangePassword[redacted]"; }
    }

    public enum Role {
        ADMIN("Администратор"), MANAGER("Менеджер"), VIEWER("Читатель");

        private final String label;

        Role(String label) { this.label = label; }

        public String label() { return label; }
    }

    public record User(UUID id, String email, String fullName, List<Role> roles,
                       boolean mustChangePassword) {
        public boolean admin() { return roles.contains(Role.ADMIN); }
        public boolean canWriteOrders() { return admin() || roles.contains(Role.MANAGER); }
    }

    public record Tokens(String accessToken, String refreshToken, long expiresIn, User user) {
        @Override public String toString() { return "Tokens[redacted]"; }
    }
}

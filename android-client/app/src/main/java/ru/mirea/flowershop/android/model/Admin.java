package ru.mirea.flowershop.android.model;

import java.util.List;
import java.util.UUID;
import ru.mirea.flowershop.android.model.AuthModels.Role;

public final class Admin {
    private Admin() {}

    public record CreateUser(String fullName, String email, List<Role> roles, String temporaryPassword) {
        @Override public String toString() { return "CreateUser[redacted]"; }
    }

    public record UpdateUser(String fullName, String email, List<Role> roles, boolean active) {}

    public record ResetPassword(String temporaryPassword) {
        @Override public String toString() { return "ResetPassword[redacted]"; }
    }

    public record Account(UUID id, String fullName, String email, List<Role> roles, boolean active,
                          boolean mustChangePassword, String createdAt, String updatedAt) {}

    public record Event(UUID id, UUID userId, String userFullName, String userEmail, String eventType,
                        String entityType, UUID entityId, String description, String correlationId,
                        String createdAt) {}
}

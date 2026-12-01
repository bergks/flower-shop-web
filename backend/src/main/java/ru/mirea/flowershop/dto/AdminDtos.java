package ru.mirea.flowershop.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import ru.mirea.flowershop.domain.RoleName;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class AdminDtos {
    private AdminDtos() {}

    public record CreateUser(@NotBlank @Size(max = 150) @Pattern(regexp = "[^\\x00]*") String fullName,
                             @NotBlank @Email @Size(max = 150) String email,
                             @NotEmpty Set<@NotNull RoleName> roles,
                             @NotBlank @Size(max = 72)
                             @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String temporaryPassword) {
        @Override public String toString() { return "CreateUser[redacted]"; }
    }

    public record UpdateUser(@NotBlank @Size(max = 150) @Pattern(regexp = "[^\\x00]*") String fullName,
                             @NotBlank @Email @Size(max = 150) String email,
                             @NotEmpty Set<@NotNull RoleName> roles, @NotNull Boolean active) {}

    public record ResetPassword(@NotBlank @Size(max = 72)
                                @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String temporaryPassword) {
        @Override public String toString() { return "ResetPassword[redacted]"; }
    }

    public record UserView(UUID id, String fullName, String email, List<RoleName> roles, boolean active,
                           boolean mustChangePassword, OffsetDateTime createdAt, OffsetDateTime updatedAt) {}

    public record UserQuery(@Pattern(regexp = "[^\\x00]*") String search, RoleName role, Boolean active,
                            String sort, @Min(0) Integer page, @Min(1) @Max(100) Integer size) {}

    public record AuditQuery(@Pattern(regexp = "[^\\x00]*") String search, UUID userId,
                             @Size(max = 50) @Pattern(regexp = "[^\\x00]*") String eventType,
                             @Size(max = 50) @Pattern(regexp = "[^\\x00]*") String entityType, UUID entityId,
                             @Size(max = 100) @Pattern(regexp = "[^\\x00]*") String correlationId,
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime dateFrom,
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime dateTo,
                             String sort, @Min(0) Integer page, @Min(1) @Max(100) Integer size) {}

    public record AuditView(UUID id, UUID userId, String userFullName, String userEmail, String eventType,
                            String entityType, UUID entityId, String description, String correlationId,
                            OffsetDateTime createdAt) {}

    public record PageView<T>(List<T> content, int page, int size, long totalElements, int totalPages) {}
}

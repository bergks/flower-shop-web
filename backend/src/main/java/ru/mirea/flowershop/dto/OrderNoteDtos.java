package ru.mirea.flowershop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.time.OffsetDateTime;
import java.util.UUID;

public final class OrderNoteDtos {
    private OrderNoteDtos() {}

    public record Write(@NotBlank @Pattern(regexp = "[^\\x00]*") String content, boolean pinned) {}

    public record View(UUID id, UUID orderId, UUID authorId, String content, boolean pinned,
                       OffsetDateTime createdAt, OffsetDateTime updatedAt, String authorName) {}
}

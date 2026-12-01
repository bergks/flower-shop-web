package ru.mirea.flowershop.dto;

import jakarta.validation.constraints.*;
import ru.mirea.flowershop.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class OrderDtos {
    private OrderDtos() {}
    public record Create(@NotNull UUID customerId, @NotNull UUID bouquetId,
            @Min(1) @Max(999) int quantity, @NotNull @PastOrPresent LocalDate orderDate,
            LocalDate deliveryDate, @Size(max=1000) String description, boolean paid) {}
    public record Update(@NotNull UUID customerId, @NotNull UUID bouquetId,
            @Min(1) @Max(999) int quantity, @NotNull @PastOrPresent LocalDate orderDate,
            LocalDate deliveryDate, @Size(max=1000) String description,
            @NotNull OrderStatus status, boolean paid, @NotNull @PositiveOrZero Long version) {}
    public record View(UUID id, String orderNumber, UUID customerId, String customerName,
            UUID bouquetId, String bouquetName, int quantity, BigDecimal totalPrice,
            String amountCategory, OrderStatus status, LocalDate orderDate, LocalDate deliveryDate,
            String description, boolean paid, boolean archived, long version) {}
}

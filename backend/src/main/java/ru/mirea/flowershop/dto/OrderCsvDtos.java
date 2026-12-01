package ru.mirea.flowershop.dto;

import ru.mirea.flowershop.domain.OrderStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class OrderCsvDtos {
    private OrderCsvDtos() {}

    public enum Mode { CREATE_ONLY, UPSERT }
    public enum Action { CREATE, UPDATE, ERROR }

    public record RowData(UUID customerId, UUID bouquetId, Integer quantity, LocalDate orderDate,
                          LocalDate deliveryDate, OrderStatus status, Boolean paid, String description, Long version) {}

    public record RowError(String field, String code, String message) {}

    public record RowResult(long row, Action action, UUID id, String orderNumber, RowData data, List<RowError> errors) {}

    public record Result(int total, int created, int updated, int failed, List<RowResult> rows) {}
}

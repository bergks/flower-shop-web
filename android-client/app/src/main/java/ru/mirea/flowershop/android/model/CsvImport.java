package ru.mirea.flowershop.android.model;

import java.util.List;
import java.util.UUID;
import ru.mirea.flowershop.android.model.Orders.Status;

public final class CsvImport {
    private CsvImport() {}

    public enum Mode { CREATE_ONLY, UPSERT }
    public enum Action { CREATE, UPDATE, ERROR }
    public record RowData(UUID customerId, UUID bouquetId, Integer quantity, String orderDate,
                          String deliveryDate, Status status, Boolean paid, String description, Long version) {}
    public record RowError(String field, String code, String message) {}
    public record RowResult(long row, Action action, UUID id, String orderNumber, RowData data, List<RowError> errors) {}
    public record Result(int total, int created, int updated, int failed, List<RowResult> rows) {}
}

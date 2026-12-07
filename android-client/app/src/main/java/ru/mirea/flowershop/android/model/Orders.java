package ru.mirea.flowershop.android.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class Orders {
    private Orders() {}

    public enum Status { NEW, CONFIRMED, IN_DELIVERY, DELIVERED, CANCELLED }
    public enum Category { LOW, MEDIUM, HIGH }
    public enum Operation { ARCHIVE, RESTORE, CHANGE_STATUS, ADD_TAG, REMOVE_TAG }

    public record Order(UUID id, String orderNumber, UUID customerId, String customerName,
                        UUID bouquetId, String bouquetName, int quantity, BigDecimal totalPrice,
                        Category amountCategory, Status status, String orderDate, String deliveryDate,
                        String description, boolean paid, boolean archived, long version,
                        String createdAt, String updatedAt) {}

    public record Page<T>(List<T> content, int page, int size, long totalElements, int totalPages) {}
    public record Note(UUID id, UUID orderId, UUID authorId, String content, boolean pinned,
                       String createdAt, String updatedAt, String authorName) {}
    public record WriteNote(String content, boolean pinned) {}
    public record Tags(List<String> tags, long version) {}
    public record ChangeTag(String tag, long version) {}
    public record BulkItem(UUID id, long version) {}
    public record BulkRequest(Operation operation, List<BulkItem> items, Status status, String tag) {}
    public record BulkItemResult(UUID id, boolean success, String code, String message, Long version) {}
    public record BulkResult(int total, int succeeded, int failed, List<BulkItemResult> results) {}
    public record Create(UUID customerId, UUID bouquetId, int quantity, String orderDate,
                         String deliveryDate, String description, boolean paid) {}
    public record Update(UUID customerId, UUID bouquetId, int quantity, String orderDate,
                         String deliveryDate, String description, Status status, boolean paid, long version) {}
}

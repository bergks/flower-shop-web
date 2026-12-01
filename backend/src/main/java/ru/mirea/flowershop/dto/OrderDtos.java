package ru.mirea.flowershop.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.util.StdConverter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import ru.mirea.flowershop.domain.AmountCategory;
import ru.mirea.flowershop.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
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
            String description, boolean paid, boolean archived, long version,
            OffsetDateTime createdAt, OffsetDateTime updatedAt) {}

    public enum PriceOperator { EQ, GT, GTE, LT, LTE }

    public record Query(
            String search, UUID customerId, UUID bouquetId, OrderStatus status, Boolean paid,
            @Schema(defaultValue = "false") Boolean archived,
            AmountCategory amountCategory, @Pattern(regexp = "[^\\x00]{0,50}") String tag,
            PriceOperator priceOperator, @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal priceValue,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @Schema(defaultValue = "orderDate,desc", description = "orderDate, totalPrice or customerName, followed by asc or desc")
            String sort,
            @Min(0) @Schema(defaultValue = "0") Integer page,
            @Min(1) @Max(100) @Schema(defaultValue = "20") Integer size) {
        public Query {
            tag = normalizeTag(tag);
        }
    }

    public record PageView(List<View> content, int page, int size, long totalElements, int totalPages) {}

    private static final String TAG_PATTERN = "[^\\x00]{1,50}";

    public record TagChange(@NotBlank @Pattern(regexp = TAG_PATTERN) String tag,
                            @NotNull @PositiveOrZero @JsonDeserialize(converter = ExactVersion.class) Long version) {
        public TagChange {
            tag = normalizeTag(tag);
        }
    }

    public record TagView(List<String> tags, long version) {}

    public enum BulkOperation { ARCHIVE, RESTORE, CHANGE_STATUS, ADD_TAG, REMOVE_TAG }

    public record BulkItem(@NotNull UUID id,
                           @NotNull @PositiveOrZero @JsonDeserialize(converter = ExactVersion.class) Long version) {}

    public record BulkRequest(@NotNull BulkOperation operation,
                              @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid BulkItem> items,
                              OrderStatus status, @Pattern(regexp = TAG_PATTERN) String tag) {
        public BulkRequest {
            tag = normalizeTag(tag);
        }
    }

    public record BulkItemResult(UUID id, boolean success, String code, String message, Long version) {}

    public record BulkResult(int total, int succeeded, int failed, List<BulkItemResult> results) {}

    private static String normalizeTag(String tag) {
        return tag == null ? null : tag.strip();
    }

    public static final class ExactVersion extends StdConverter<BigDecimal, Long> {
        @Override
        public Long convert(BigDecimal value) {
            return value.longValueExact();
        }
    }
}

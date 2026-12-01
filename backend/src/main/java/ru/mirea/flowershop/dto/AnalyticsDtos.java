package ru.mirea.flowershop.dto;

import ru.mirea.flowershop.domain.AmountCategory;
import ru.mirea.flowershop.domain.OrderStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class AnalyticsDtos {
    private AnalyticsDtos() {}

    public record Summary(Metrics metrics, List<StatusCount> byStatus, List<RelatedCount> byCustomer,
                          List<RelatedCount> byBouquet, List<CategoryCount> byAmountCategory,
                          RelatedCount mostPopularBouquet) {}

    public record Metrics(long totalOrders, long nonArchivedOrders, long archivedOrders, long paidOrders,
                          BigDecimal averageOrderPrice, BigDecimal minOrderPrice, BigDecimal maxOrderPrice,
                          long totalCustomers, long totalBouquets, BigDecimal deliveredRevenue,
                          BigDecimal cancellationRatePercent) {}

    public record StatusCount(OrderStatus status, long count) {}

    public record CategoryCount(AmountCategory category, long count) {}

    public record RelatedCount(UUID id, String name, long count) {}
}

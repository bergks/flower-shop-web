package ru.mirea.flowershop.android.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import ru.mirea.flowershop.android.model.Orders.Category;
import ru.mirea.flowershop.android.model.Orders.Status;

public final class Analytics {
    private Analytics() {}

    public record Summary(Metrics metrics, List<StatusCount> byStatus, List<RelatedCount> byCustomer,
                          List<RelatedCount> byBouquet, List<CategoryCount> byAmountCategory,
                          RelatedCount mostPopularBouquet) {}
    public record Metrics(long totalOrders, long nonArchivedOrders, long archivedOrders, long paidOrders,
                          BigDecimal averageOrderPrice, BigDecimal minOrderPrice, BigDecimal maxOrderPrice,
                          long totalCustomers, long totalBouquets, BigDecimal deliveredRevenue,
                          BigDecimal cancellationRatePercent) {}
    public record StatusCount(Status status, long count) {}
    public record CategoryCount(Category category, long count) {}
    public record RelatedCount(UUID id, String name, long count) {}
}

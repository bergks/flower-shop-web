package ru.mirea.flowershop.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.AmountCategory;
import ru.mirea.flowershop.domain.OrderStatus;
import ru.mirea.flowershop.dto.AnalyticsDtos.*;
import ru.mirea.flowershop.repository.BouquetRepository;
import ru.mirea.flowershop.repository.CustomerRepository;
import ru.mirea.flowershop.repository.OrderRepository;
import ru.mirea.flowershop.repository.OrderRepository.RelatedTotal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;

@Service
public class AnalyticsService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final OrderRepository orders;
    private final CustomerRepository customers;
    private final BouquetRepository bouquets;

    public AnalyticsService(OrderRepository orders, CustomerRepository customers, BouquetRepository bouquets) {
        this.orders = orders;
        this.customers = customers;
        this.bouquets = bouquets;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Summary summary() {
        var totals = orders.analyticsTotals(OrderStatus.DELIVERED, AmountCategory.MEDIUM_MIN, AmountCategory.HIGH_MIN);
        var statusCounts = new EnumMap<OrderStatus, Long>(OrderStatus.class);
        orders.analyticsByStatus().forEach(row -> statusCounts.put(row.getStatus(), row.getCount()));
        var byStatus = Arrays.stream(OrderStatus.values())
                .map(status -> new StatusCount(status, statusCounts.getOrDefault(status, 0L))).toList();

        long total = totals.getTotalOrders();
        long archived = totals.getArchivedOrders();
        long cancelled = statusCounts.getOrDefault(OrderStatus.CANCELLED, 0L);
        // JPQL AVG returns Double. Divide the exact database sum and count as BigDecimal.
        BigDecimal average = total == 0 ? null : divide(totals.getTotalPrice(), total);
        BigDecimal cancelledPercent = total == 0 ? ZERO : divide(BigDecimal.valueOf(cancelled).movePointRight(2), total);
        var metrics = new Metrics(total, total - archived, archived, totals.getPaidOrders(),
                average, totals.getMinPrice(), totals.getMaxPrice(), customers.count(), bouquets.count(),
                Objects.requireNonNullElse(totals.getDeliveredRevenue(), ZERO), cancelledPercent);

        var byCustomer = orders.analyticsByCustomer().stream().map(AnalyticsService::related).toList();
        var byBouquet = orders.analyticsByBouquet().stream().map(AnalyticsService::related).toList();
        var byCategory = List.of(new CategoryCount(AmountCategory.LOW, totals.getLowCount()),
                new CategoryCount(AmountCategory.MEDIUM, totals.getMediumCount()),
                new CategoryCount(AmountCategory.HIGH, totals.getHighCount()));
        var popular = orders.analyticsMostPopularBouquet(OrderStatus.CANCELLED, PageRequest.of(0, 1))
                .stream().findFirst().map(AnalyticsService::related).orElse(null);
        return new Summary(metrics, byStatus, byCustomer, byBouquet, byCategory, popular);
    }

    private static BigDecimal divide(BigDecimal numerator, long denominator) {
        return numerator.divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private static RelatedCount related(RelatedTotal row) {
        return new RelatedCount(row.getId(), row.getName(), row.getCount());
    }
}

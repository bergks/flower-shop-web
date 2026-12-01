package ru.mirea.flowershop.filter;

import jakarta.persistence.criteria.Predicate;
import org.hibernate.query.criteria.JpaExpression;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import ru.mirea.flowershop.domain.AmountCategory;
import ru.mirea.flowershop.domain.Order;
import ru.mirea.flowershop.dto.OrderDtos.Query;
import ru.mirea.flowershop.error.ApiException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

public final class OrderSpecifications {
    private static final char LIKE_ESCAPE = '!';

    private OrderSpecifications() {}

    public static Specification<Order> matching(Query filters) {
        if ((filters.priceOperator() == null) != (filters.priceValue() == null)) {
            throw invalidFilter("priceOperator and priceValue must be provided together");
        }
        if (filters.dateFrom() != null && filters.dateTo() != null
                && filters.dateFrom().isAfter(filters.dateTo())) {
            throw invalidFilter("dateFrom must not be later than dateTo");
        }

        return (order, query, cb) -> {
            var conditions = new ArrayList<Predicate>();
            conditions.add(cb.equal(order.get("archived"), Boolean.TRUE.equals(filters.archived())));

            if (filters.search() != null && !filters.search().isBlank()) {
                var pattern = searchPattern(filters.search());
                // Hibernate's cast renders an SQL cast, so numeric totals can be searched as text.
                var priceText = ((JpaExpression<BigDecimal>) order.<BigDecimal>get("totalPrice")).cast(String.class);
                conditions.add(cb.or(
                        cb.like(cb.lower(order.get("orderNumber")), pattern, LIKE_ESCAPE),
                        cb.like(cb.lower(order.get("customer").get("fullName")), pattern, LIKE_ESCAPE),
                        cb.like(cb.lower(order.get("bouquet").get("name")), pattern, LIKE_ESCAPE),
                        cb.like(cb.lower(order.get("description")), pattern, LIKE_ESCAPE),
                        cb.like(priceText, pattern, LIKE_ESCAPE)));
            }
            if (filters.customerId() != null) {
                conditions.add(cb.equal(order.get("customer").get("id"), filters.customerId()));
            }
            if (filters.bouquetId() != null) {
                conditions.add(cb.equal(order.get("bouquet").get("id"), filters.bouquetId()));
            }
            if (filters.status() != null) {
                conditions.add(cb.equal(order.get("status"), filters.status()));
            }
            if (filters.paid() != null) {
                conditions.add(cb.equal(order.get("paid"), filters.paid()));
            }
            if (filters.tag() != null && !filters.tag().isEmpty()) {
                conditions.add(cb.isMember(filters.tag(), order.<Set<String>>get("tags")));
            }

            var date = order.<LocalDate>get("orderDate");
            if (filters.dateFrom() != null) {
                conditions.add(cb.greaterThanOrEqualTo(date, filters.dateFrom()));
            }
            if (filters.dateTo() != null) {
                conditions.add(cb.lessThanOrEqualTo(date, filters.dateTo()));
            }

            var price = order.<BigDecimal>get("totalPrice");
            if (filters.amountCategory() != null) {
                conditions.add(switch (filters.amountCategory()) {
                    case LOW -> cb.lessThan(price, AmountCategory.MEDIUM_MIN);
                    case MEDIUM -> cb.and(cb.greaterThanOrEqualTo(price, AmountCategory.MEDIUM_MIN),
                            cb.lessThan(price, AmountCategory.HIGH_MIN));
                    case HIGH -> cb.greaterThanOrEqualTo(price, AmountCategory.HIGH_MIN);
                });
            }
            if (filters.priceOperator() != null) {
                var value = filters.priceValue();
                conditions.add(switch (filters.priceOperator()) {
                    case EQ -> cb.equal(price, value);
                    case GT -> cb.greaterThan(price, value);
                    case GTE -> cb.greaterThanOrEqualTo(price, value);
                    case LT -> cb.lessThan(price, value);
                    case LTE -> cb.lessThanOrEqualTo(price, value);
                });
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    private static String searchPattern(String search) {
        return "%" + search.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static ApiException invalidFilter(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
    }
}

package ru.mirea.flowershop.domain;

import java.math.BigDecimal;

public enum AmountCategory {
    LOW, MEDIUM, HIGH;

    public static final BigDecimal MEDIUM_MIN = new BigDecimal("3000");
    public static final BigDecimal HIGH_MIN = new BigDecimal("5000");

    public static AmountCategory fromPrice(BigDecimal price) {
        if (price.compareTo(MEDIUM_MIN) < 0) {
            return LOW;
        }
        return price.compareTo(HIGH_MIN) < 0 ? MEDIUM : HIGH;
    }
}

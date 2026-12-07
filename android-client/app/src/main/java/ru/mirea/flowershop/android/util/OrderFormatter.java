package ru.mirea.flowershop.android.util;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import ru.mirea.flowershop.android.model.Orders.Order;
import ru.mirea.flowershop.android.model.Orders.Status;

public final class OrderFormatter {
    private OrderFormatter() {}

    public static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("ru-RU")).format(amount);
    }

    public static String status(Status status) {
        if (status == null) return "Неизвестный статус";
        return switch (status) {
            case NEW -> "Новый";
            case CONFIRMED -> "Подтверждён";
            case IN_DELIVERY -> "В доставке";
            case DELIVERED -> "Доставлен";
            case CANCELLED -> "Отменён";
        };
    }

    public static String summary(Order order) {
        return order.orderNumber() + " · " + order.customerName() + "\n" +
                order.bouquetName() + " × " + order.quantity() + " · " + money(order.totalPrice()) + "\n" +
                status(order.status()) + " · " + (order.paid() ? "Оплачен" : "Не оплачен") + "\n" +
                order.orderDate() + " · " + category(order.amountCategory());
    }

    public static String category(ru.mirea.flowershop.android.model.Orders.Category category) {
        if (category == null) return "Неизвестная категория";
        return switch (category) {
            case LOW -> "Низкая";
            case MEDIUM -> "Средняя";
            case HIGH -> "Высокая";
        };
    }
}

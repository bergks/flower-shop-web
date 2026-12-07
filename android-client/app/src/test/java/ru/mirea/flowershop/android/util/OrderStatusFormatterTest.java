package ru.mirea.flowershop.android.util;

import org.junit.Test;
import static org.junit.Assert.*;
import static ru.mirea.flowershop.android.model.Orders.Status.*;

public class OrderStatusFormatterTest {
    @Test public void localizesAllKnownStatuses() {
        assertEquals("Новый", OrderFormatter.status(NEW));
        assertEquals("Подтверждён", OrderFormatter.status(CONFIRMED));
        assertEquals("В доставке", OrderFormatter.status(IN_DELIVERY));
        assertEquals("Доставлен", OrderFormatter.status(DELIVERED));
        assertEquals("Отменён", OrderFormatter.status(CANCELLED));
    }

    @Test public void handlesUnknownServerStatus() {
        assertEquals("Неизвестный статус", OrderFormatter.status(null));
    }
}

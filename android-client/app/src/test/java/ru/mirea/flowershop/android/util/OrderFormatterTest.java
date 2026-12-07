package ru.mirea.flowershop.android.util;

import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.*;

public class OrderFormatterTest {
    @Test public void formatsRublesAndKopecksWithRussianSeparators() {
        String formatted = OrderFormatter.money(new BigDecimal("5000.01"))
                .replace('\u00a0', ' ').replace('\u202f', ' ');
        assertEquals("5 000,01 ₽", formatted);
    }
}

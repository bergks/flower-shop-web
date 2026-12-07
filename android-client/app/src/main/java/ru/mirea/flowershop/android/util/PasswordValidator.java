package ru.mirea.flowershop.android.util;

import java.nio.charset.StandardCharsets;

public final class PasswordValidator {
    private PasswordValidator() {}

    public static boolean accepts(String value) {
        return value != null && value.codePoints().anyMatch(code -> !Character.isWhitespace(code))
                && value.codePointCount(0, value.length()) >= 12
                && value.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}

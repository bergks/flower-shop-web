package ru.mirea.flowershop.android.util;

import org.junit.Test;
import static org.junit.Assert.*;

public class PasswordValidatorTest {
    @Test public void acceptsTheSameCharacterAndByteLimitsAsBackend() {
        assertTrue(PasswordValidator.accepts("abcdefghijkl"));
        assertTrue(PasswordValidator.accepts("я".repeat(36)));
        assertTrue(PasswordValidator.accepts("🌷".repeat(12)));
        assertFalse(PasswordValidator.accepts("abcdefghijk"));
        assertFalse(PasswordValidator.accepts("я".repeat(37)));
        assertFalse(PasswordValidator.accepts(" ".repeat(12)));
        assertFalse(PasswordValidator.accepts(null));
    }
}

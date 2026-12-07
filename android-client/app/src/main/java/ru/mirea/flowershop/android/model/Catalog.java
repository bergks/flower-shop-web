package ru.mirea.flowershop.android.model;

import java.math.BigDecimal;
import java.util.UUID;

public final class Catalog {
    private Catalog() {}

    public record Customer(UUID id, String fullName, String phone, String email, boolean active) {}
    public record CustomerRequest(String fullName, String phone, String email) {}
    public record Bouquet(UUID id, String name, String description, BigDecimal price, boolean active) {}
    public record BouquetRequest(String name, String description, BigDecimal price) {}
}

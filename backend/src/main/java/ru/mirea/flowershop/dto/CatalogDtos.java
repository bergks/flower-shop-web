package ru.mirea.flowershop.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

public final class CatalogDtos {
    private CatalogDtos() {}
    public record CustomerRequest(@NotBlank @Size(max=150) String fullName,
            @NotBlank @Size(max=30) @Pattern(regexp="(?=(?:\\D*\\d){10,15}\\D*$)[0-9+()\\- ]{10,30}") String phone,
            @NotBlank @Email @Size(max=150) String email) {}
    public record CustomerView(UUID id, String fullName, String phone, String email, boolean active) {}
    public record BouquetRequest(@NotBlank @Size(max=150) String name,
            @Size(max=1000) String description,
            @NotNull @DecimalMin("0.01") @Digits(integer=8, fraction=2) BigDecimal price) {}
    public record BouquetView(UUID id, String name, String description, BigDecimal price, boolean active) {}
}

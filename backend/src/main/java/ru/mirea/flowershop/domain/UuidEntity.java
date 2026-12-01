package ru.mirea.flowershop.domain;

import jakarta.persistence.*;
import java.util.UUID;

@MappedSuperclass
public abstract class UuidEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
}

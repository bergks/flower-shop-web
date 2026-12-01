package ru.mirea.flowershop.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="bouquets")
public class Bouquet extends UuidEntity {
 @Column(nullable=false,length=150) private String name;
 @Column(columnDefinition="text") private String description;
 @Column(nullable=false,precision=10,scale=2) private BigDecimal price;
 @Column(nullable=false) private boolean active=true;
 public String getName(){return name;} public void setName(String v){name=v;}
 public String getDescription(){return description;} public void setDescription(String v){description=v;}
 public BigDecimal getPrice(){return price;} public void setPrice(BigDecimal v){price=v;}
 public boolean isActive(){return active;} public void setActive(boolean v){active=v;}
}

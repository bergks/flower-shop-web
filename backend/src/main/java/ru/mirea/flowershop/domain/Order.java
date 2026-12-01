package ru.mirea.flowershop.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity @Table(name="orders")
public class Order extends UuidEntity {
 @Column(name="order_number",nullable=false,unique=true,length=50) private String orderNumber;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="customer_id",nullable=false) private Customer customer;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="bouquet_id",nullable=false) private Bouquet bouquet;
 @Column(nullable=false) private int quantity;
 @Column(name="total_price",nullable=false,precision=10,scale=2) private BigDecimal totalPrice;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private OrderStatus status;
 @Column(name="order_date",nullable=false) private LocalDate orderDate;
 @Column(name="delivery_date") private LocalDate deliveryDate;
 @Column(length=1000) private String description;
 @Column(nullable=false) private boolean paid;
 @Column(nullable=false) private boolean archived;
 @Version @Column(nullable=false) private long version;
 @Column(name="created_at",nullable=false) private OffsetDateTime createdAt;
 @Column(name="updated_at",nullable=false) private OffsetDateTime updatedAt;
 @ElementCollection @CollectionTable(name="order_tags",joinColumns=@JoinColumn(name="order_id")) @Column(name="tag",nullable=false,length=50) private Set<String> tags=new LinkedHashSet<>();
 public String getOrderNumber(){return orderNumber;} public void setOrderNumber(String v){orderNumber=v;}
 public Customer getCustomer(){return customer;} public void setCustomer(Customer v){customer=v;}
 public Bouquet getBouquet(){return bouquet;} public void setBouquet(Bouquet v){bouquet=v;}
 public int getQuantity(){return quantity;} public void setQuantity(int v){quantity=v;}
 public BigDecimal getTotalPrice(){return totalPrice;} public void setTotalPrice(BigDecimal v){totalPrice=v;}
 public OrderStatus getStatus(){return status;} public void setStatus(OrderStatus v){status=v;}
 public LocalDate getOrderDate(){return orderDate;} public void setOrderDate(LocalDate v){orderDate=v;}
 public LocalDate getDeliveryDate(){return deliveryDate;} public void setDeliveryDate(LocalDate v){deliveryDate=v;}
 public String getDescription(){return description;} public void setDescription(String v){description=v;}
 public boolean isPaid(){return paid;} public void setPaid(boolean v){paid=v;}
 public boolean isArchived(){return archived;} public void setArchived(boolean v){archived=v;}
 public long getVersion(){return version;}
 public OffsetDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(OffsetDateTime v){createdAt=v;}
 public OffsetDateTime getUpdatedAt(){return updatedAt;} public void setUpdatedAt(OffsetDateTime v){updatedAt=v;}
 public Set<String> getTags(){return tags;}
}

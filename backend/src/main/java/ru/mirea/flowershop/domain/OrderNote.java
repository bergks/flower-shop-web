package ru.mirea.flowershop.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity @Table(name="order_notes")
public class OrderNote extends UuidEntity {
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="order_id",nullable=false) private Order order;
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="author_id",nullable=false) private UserAccount author;
 @Column(nullable=false,columnDefinition="text") private String content;
 @Column(nullable=false) private boolean pinned;
 @Column(name="created_at",nullable=false) private OffsetDateTime createdAt;
 @Column(name="updated_at",nullable=false) private OffsetDateTime updatedAt;
 public Order getOrder(){return order;} public void setOrder(Order v){order=v;}
 public UserAccount getAuthor(){return author;} public void setAuthor(UserAccount v){author=v;}
 public String getContent(){return content;} public void setContent(String v){content=v;}
 public boolean isPinned(){return pinned;} public void setPinned(boolean v){pinned=v;}
 public OffsetDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(OffsetDateTime v){createdAt=v;}
 public OffsetDateTime getUpdatedAt(){return updatedAt;} public void setUpdatedAt(OffsetDateTime v){updatedAt=v;}
}

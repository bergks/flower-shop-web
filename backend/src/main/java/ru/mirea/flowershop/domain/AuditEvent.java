package ru.mirea.flowershop.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity @Table(name="audit_events")
public class AuditEvent extends UuidEntity {
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id") private UserAccount user;
 @Column(name="event_type",nullable=false,length=50) private String eventType;
 @Column(name="entity_type",nullable=false,length=50) private String entityType;
 @Column(name="entity_id") private java.util.UUID entityId;
 @Column(nullable=false,columnDefinition="text") private String description;
 @Column(name="correlation_id",length=100) private String correlationId;
 @Column(name="created_at",nullable=false) private OffsetDateTime createdAt;
 public UserAccount getUser(){return user;} public void setUser(UserAccount v){user=v;}
 public String getEventType(){return eventType;} public void setEventType(String v){eventType=v;}
 public String getEntityType(){return entityType;} public void setEntityType(String v){entityType=v;}
 public java.util.UUID getEntityId(){return entityId;} public void setEntityId(java.util.UUID v){entityId=v;}
 public String getDescription(){return description;} public void setDescription(String v){description=v;}
 public String getCorrelationId(){return correlationId;} public void setCorrelationId(String v){correlationId=v;}
 public OffsetDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(OffsetDateTime v){createdAt=v;}
}

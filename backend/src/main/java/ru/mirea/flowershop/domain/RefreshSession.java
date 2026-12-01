package ru.mirea.flowershop.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name="refresh_sessions")
public class RefreshSession extends UuidEntity {
 @ManyToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="user_id",nullable=false) private UserAccount user;
 @Column(name="token_hash",nullable=false,unique=true,length=255) private String tokenHash;
 @Column(name="created_at",nullable=false) private OffsetDateTime createdAt;
 @Column(name="expires_at",nullable=false) private OffsetDateTime expiresAt;
 @Column(name="revoked_at") private OffsetDateTime revokedAt;
 public UserAccount getUser(){return user;} public void setUser(UserAccount v){user=v;}
 public String getTokenHash(){return tokenHash;} public void setTokenHash(String v){tokenHash=v;}
 public OffsetDateTime getCreatedAt(){return createdAt;} public void setCreatedAt(OffsetDateTime v){createdAt=v;}
 public OffsetDateTime getExpiresAt(){return expiresAt;} public void setExpiresAt(OffsetDateTime v){expiresAt=v;}
 public OffsetDateTime getRevokedAt(){return revokedAt;} public void setRevokedAt(OffsetDateTime v){revokedAt=v;}
}

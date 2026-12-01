package ru.mirea.flowershop.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity @Table(name="user_accounts")
public class UserAccount extends UuidEntity {
 @Column(nullable=false,length=150,unique=true) private String email;
 @Column(name="full_name",nullable=false,length=150) private String fullName;
 @Column(name="password_hash",nullable=false,length=255) private String passwordHash;
 @Column(nullable=false) private boolean active;
 @Column(name="must_change_password",nullable=false) private boolean mustChangePassword;
 @Column(name="failed_login_attempts",nullable=false) private int failedLoginAttempts;
 @Column(name="locked_until") private OffsetDateTime lockedUntil;
 @Column(name="created_at",nullable=false) private OffsetDateTime createdAt;
 @Column(name="updated_at",nullable=false) private OffsetDateTime updatedAt;
 @ManyToMany(fetch=FetchType.LAZY) @JoinTable(name="user_roles",joinColumns=@JoinColumn(name="user_id"),inverseJoinColumns=@JoinColumn(name="role_id")) private java.util.Set<Role> roles=new java.util.HashSet<>();
 @PrePersist void created(){createdAt=updatedAt=OffsetDateTime.now();}
 @PreUpdate public void touch(){updatedAt=OffsetDateTime.now();}
 public String getEmail(){return email;} public void setEmail(String v){email=v;}
 public String getFullName(){return fullName;} public void setFullName(String v){fullName=v;}
 public String getPasswordHash(){return passwordHash;} public void setPasswordHash(String v){passwordHash=v;}
 public boolean isActive(){return active;} public void setActive(boolean v){active=v;}
 public boolean isMustChangePassword(){return mustChangePassword;} public void setMustChangePassword(boolean v){mustChangePassword=v;}
 public int getFailedLoginAttempts(){return failedLoginAttempts;} public void setFailedLoginAttempts(int v){failedLoginAttempts=v;}
 public OffsetDateTime getLockedUntil(){return lockedUntil;} public void setLockedUntil(OffsetDateTime v){lockedUntil=v;}
 public OffsetDateTime getCreatedAt(){return createdAt;}
 public OffsetDateTime getUpdatedAt(){return updatedAt;}
 public java.util.Set<Role> getRoles(){return roles;}
}

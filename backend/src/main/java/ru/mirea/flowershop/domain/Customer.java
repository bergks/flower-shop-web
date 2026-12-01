package ru.mirea.flowershop.domain;

import jakarta.persistence.*;

@Entity @Table(name="customers")
public class Customer extends UuidEntity {
 @Column(name="full_name",nullable=false,length=150) private String fullName;
 @Column(nullable=false,length=30) private String phone;
 @Column(nullable=false,length=150) private String email;
 @Column(nullable=false) private boolean active=true;
 public String getFullName(){return fullName;} public void setFullName(String v){fullName=v;}
 public String getPhone(){return phone;} public void setPhone(String v){phone=v;}
 public String getEmail(){return email;} public void setEmail(String v){email=v;}
 public boolean isActive(){return active;} public void setActive(boolean v){active=v;}
}

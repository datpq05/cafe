package com.artisan.cafe.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/** Điểm và tổng chi tiêu do database tính; không ghi từ Java. */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String fullName;
    private String phone;
    private String email;
    private String passwordHash;
    private OffsetDateTime passwordChangedAt;
    private OffsetDateTime emailVerifiedAt;
    private Long registeredBy;
    private OffsetDateTime activatedAt;
    private String googleSubject;
    private String avatarUrl;
    private LocalDate birthday;
    private String address;
    private String taxCode;
    private String companyName;
    private String invoiceEmail;
    @Column(insertable = false, updatable = false)
    private long pointsBalance;
    @Column(insertable = false, updatable = false)
    private long totalSpent;
    private boolean isActive = true;
    @Column(insertable = false, updatable = false)
    private int failedLogins;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime loginLockedUntil;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime lastFailedLoginAt;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime updatedAt;
}

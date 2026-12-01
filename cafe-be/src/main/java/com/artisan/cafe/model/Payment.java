package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.PaymentMethod;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.common.enums.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/** change_due do database tính; paid_at được database điền nếu null khi PAID. */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private long orderId;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private PaymentMethod method;

    @Column(updatable = false)
    private long amount;

    @Column(updatable = false)
    private Long tendered;

    @Column(insertable = false, updatable = false)
    private Long changeDue;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status = PaymentStatus.PENDING;

    @Column(updatable = false)
    private Long cashShiftId;

    private String externalRef;

    private OffsetDateTime expiresAt;

    private OffsetDateTime paidAt;

    @Column(updatable = false)
    private Long receivedBy;

    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private PaymentProvider provider;

    @Column(updatable = false)
    private String providerTxnRef;
}

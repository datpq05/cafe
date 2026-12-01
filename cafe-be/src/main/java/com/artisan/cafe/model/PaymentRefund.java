package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.PaymentMethod;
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

@Getter
@Setter
@Entity
@Table(name = "payment_refunds")
public class PaymentRefund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private long paymentId;

    @Column(updatable = false)
    private Long orderItemId;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private PaymentMethod method;

    @Column(updatable = false)
    private long amount;

    @Column(updatable = false)
    private String reason;

    @Column(updatable = false)
    private Long cashShiftId;

    @Column(updatable = false)
    private long approvedBy;

    @Column(updatable = false)
    private Long createdBy;

    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
}

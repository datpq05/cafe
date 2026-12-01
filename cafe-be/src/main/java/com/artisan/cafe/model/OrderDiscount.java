package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.DiscountKind;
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
@Table(name = "order_discounts")
public class OrderDiscount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private long orderId;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private DiscountKind kind;

    @Column(updatable = false)
    private Long promotionId;

    @Column(updatable = false)
    private long amount;

    @Column(updatable = false)
    private String reason;

    @Column(updatable = false)
    private Long approvedBy;

    @Column(updatable = false)
    private Long redemptionId;

    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
}

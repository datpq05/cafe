package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/** Cột do database sinh hoặc trigger tính chỉ đọc; sau khi ghi phải refresh. */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(insertable = false, updatable = false)
    private String code;
    @Column(insertable = false, updatable = false)
    private LocalDate businessDate;
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private OrderChannel channel;
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private OrderSource source;
    /** Chuyển bàn có luồng riêng ở T021, không ghi qua entity này. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "table_id", updatable = false)
    private CafeTable table;
    @Column(insertable = false, updatable = false)
    private Integer queueNumber;
    @Column(updatable = false)
    private Long parentOrderId;
    private Long customerId;
    private String guestName;
    private String guestPhone;
    private Integer guests;
    private OffsetDateTime pickupAt;
    private String cupName;
    private String note;
    @Enumerated(EnumType.STRING)
    @Column(insertable = false)
    private OrderStatus status;
    @Enumerated(EnumType.STRING)
    @Column(insertable = false, updatable = false)
    private PaymentStatus paymentStatus;
    @Column(insertable = false, updatable = false)
    private long subtotal;
    @Column(insertable = false, updatable = false)
    private long discountAmount;
    @Column(insertable = false, updatable = false)
    private long pointsUsed;
    @Column(insertable = false, updatable = false)
    private long pointsDiscount;
    @Column(insertable = false, updatable = false)
    private long total;
    private String cancelReason;
    private Long cancelApprovedBy;
    @Column(insertable = false, updatable = false)
    private UUID guestToken;
    @Column(insertable = false, updatable = false)
    private Long createdBy;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime updatedAt;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime completedAt;
}

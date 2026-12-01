package com.artisan.cafe.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** Chỉ đọc: trigger của đơn ghi lịch sử, bảng chỉ cho thêm. */
@Getter
@Setter
@Entity
@Table(name = "order_status_history")
public class OrderStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(insertable = false, updatable = false)
    private Long orderId;
    @Column(insertable = false, updatable = false)
    private String oldStatus;
    @Column(insertable = false, updatable = false)
    private String newStatus;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by", insertable = false, updatable = false)
    private Employee changedBy;
    @Column(insertable = false, updatable = false)
    private Long changedByCustomer;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime changedAt;
}

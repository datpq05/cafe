package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.AdvanceRequestStatus;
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
@Table(name = "advance_requests")
public class AdvanceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(updatable = false)
    private long employeeId;
    @Column(updatable = false)
    private long amount;
    @Column(updatable = false)
    private String reason;
    @Enumerated(EnumType.STRING)
    private AdvanceRequestStatus status = AdvanceRequestStatus.PENDING;
    @Column(updatable = false)
    private OffsetDateTime createdAt;
    private Long reviewedBy;
    private OffsetDateTime reviewedAt;
    private String rejectionReason;
    private Long cashTransactionId;
}

package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.CashShiftStatus;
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

/** Các cột expected_cash, difference, approved_at do database tính/ghi; sau khi ghi phải refresh. */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "cash_shifts")
public class CashShift {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(updatable = false)
    private String register;

    @Enumerated(EnumType.STRING)
    private CashShiftStatus status = CashShiftStatus.OPEN;

    @Column(updatable = false)
    private Long openedBy;

    @Column(insertable = false, updatable = false)
    private OffsetDateTime openedAt;

    @Column(updatable = false)
    private long openingCash;

    private Long closedBy;

    private OffsetDateTime closedAt;

    @Column(insertable = false, updatable = false)
    private Long expectedCash;

    private Long countedCash;

    @Column(insertable = false, updatable = false)
    private Long difference;

    private String reason;

    private Long leftForNext;

    private Long handedTo;

    private Long approvedBy;

    @Column(insertable = false, updatable = false)
    private OffsetDateTime approvedAt;
}

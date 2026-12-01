package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.StockDocumentKind;
import com.artisan.cafe.common.enums.StockDocumentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/** code, total_amount, posted_at, created_at do database sinh/ghi. */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "stock_documents")
public class StockDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(insertable = false, updatable = false)
    private String code;
    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private StockDocumentKind kind;
    @Enumerated(EnumType.STRING)
    private StockDocumentStatus status = StockDocumentStatus.DRAFT;
    private Long supplierId;
    private String invoiceNo;
    private String reason;
    private String attachmentUrl;
    @Column(insertable = false, updatable = false)
    private long totalAmount;
    @Column(updatable = false)
    private long createdBy;
    private Long approvedBy;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime postedAt;
    private LocalDate dueOn;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
}

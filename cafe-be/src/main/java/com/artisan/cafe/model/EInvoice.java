package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.EInvoiceStatus;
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

@Entity
@Table(name = "einvoices")
@Getter
@Setter
public class EInvoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "adjusts_id")
    private Long adjustsId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EInvoiceStatus status = EInvoiceStatus.PENDING;

    @Column(name = "invoice_number", unique = true)
    private String invoiceNumber;

    @Column(name = "tax_authority_code")
    private String taxAuthorityCode;

    @Column(name = "buyer_name")
    private String buyerName;

    @Column(name = "buyer_tax_code")
    private String buyerTaxCode;

    @Column(name = "buyer_email")
    private String buyerEmail;
    private String buyerAddress;

    @Column(nullable = false)
    private long amount;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "issued_at")
    private OffsetDateTime issuedAt;

    @Column(name = "created_at", insertable = false, updatable = false)
    private OffsetDateTime createdAt;
}

package com.artisan.cafe.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/** line_amount, system_quantity và count_system_value do database sinh/ghi. */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "stock_document_lines")
public class StockDocumentLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(updatable = false)
    private long documentId;
    private long ingredientId;
    private Long purchaseUnitId;
    private BigDecimal quantity = BigDecimal.ZERO;
    private Long unitPrice;
    @Column(insertable = false, updatable = false)
    private Long lineAmount;
    private String lotCode;
    private LocalDate expiresOn;
    @Column(insertable = false, updatable = false)
    private BigDecimal systemQuantity;
    @Column(insertable = false, updatable = false)
    private Long countSystemValue;
    private BigDecimal actualQuantity;
    private String reason;
}

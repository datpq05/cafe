package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.StockDocumentKind;
import com.artisan.cafe.common.enums.StockDocumentStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockDocumentSummaryResponse {

    private long id;
    private String code;
    private StockDocumentKind kind;
    private StockDocumentStatus status;
    private Long supplierId;
    private String supplierName;
    private String invoiceNo;
    private String reason;
    private long totalAmount;
    private long createdBy;
    private Long approvedBy;
    private OffsetDateTime postedAt;
    private LocalDate dueOn;
    private OffsetDateTime createdAt;
}

package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.EInvoiceStatus;
import java.time.OffsetDateTime;
import lombok.Data;

@Data
public class EInvoiceResponse {

    private boolean simulated = true;
    private String label = "Mô phỏng";
    private long id;
    private long orderId;
    private Long adjustsId;
    private EInvoiceStatus status;
    private String invoiceNumber;
    private String taxAuthorityCode;
    private String buyerName;
    private String buyerTaxCode;
    private String buyerEmail;
    private String buyerAddress;
    private long amount;
    private String errorMessage;
    private OffsetDateTime issuedAt;
    private OffsetDateTime createdAt;
}

package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.DiscountKind;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InvoiceDiscountResponse {

    private long id;
    private DiscountKind kind;
    private Long promotionId;
    private long amount;
    private String reason;
    private Long approvedBy;
    private OffsetDateTime createdAt;
}

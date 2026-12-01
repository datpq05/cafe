package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.PaymentMethod;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PaymentRefundResponse {

    private long id;
    private long paymentId;
    private Long orderItemId;
    private PaymentMethod method;
    private long amount;
    private String reason;
    private Long cashShiftId;
    private long approvedBy;
    private Long createdBy;
    private OffsetDateTime createdAt;
}

package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentMethod;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.common.enums.PaymentStatus;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PaymentResponse {

    private long id;
    private long orderId;
    private PaymentMethod method;
    private long amount;
    private Long tendered;
    private Long changeDue;
    private PaymentStatus status;
    private Long cashShiftId;
    private PaymentProvider provider;
    private String providerTxnRef;
    private String externalRef;
    private OffsetDateTime expiresAt;
    private OffsetDateTime paidAt;
    private Long receivedBy;
    private OffsetDateTime createdAt;
    private OrderStatus orderStatus;
    private PaymentStatus orderPaymentStatus;
    private List<PaymentRefundResponse> refunds;
}

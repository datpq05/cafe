package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class VnpayCreateResponse {

    private final long paymentId;
    private final long orderId;
    private final String orderCode;
    private final String txnRef;
    private final long amount;
    private final String paymentUrl;
    private final OffsetDateTime expiresAt;
}

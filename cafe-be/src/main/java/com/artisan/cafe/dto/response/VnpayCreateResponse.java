package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.PaymentProvider;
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
    private final PaymentProvider provider;
    private final String qrCodeUrl;
    private final String deeplink;

    public VnpayCreateResponse(long paymentId, long orderId, String orderCode, String txnRef,
                               long amount, String paymentUrl, OffsetDateTime expiresAt) {
        this(paymentId, orderId, orderCode, txnRef, amount, paymentUrl, expiresAt,
                PaymentProvider.VNPAY, null, null);
    }
}

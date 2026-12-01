package com.artisan.cafe.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
@AllArgsConstructor
public enum ErrorCode {
    INVALID_INPUT(HttpStatus.BAD_REQUEST),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE),
    IDEMPOTENCY_MISMATCH(HttpStatus.CONFLICT),
    IDEMPOTENCY_IN_PROGRESS(HttpStatus.CONFLICT),
    APPROVAL_INVALID(HttpStatus.FORBIDDEN),
    PIN_LOCKED(HttpStatus.LOCKED),
    PAYMENT_REQUIRED(HttpStatus.CONFLICT),
    ORDER_INVALID_TRANSITION(HttpStatus.CONFLICT),
    ORDER_LOCKED(HttpStatus.CONFLICT),
    TABLE_UNAVAILABLE(HttpStatus.CONFLICT),
    CHANNEL_CLOSED(HttpStatus.CONFLICT),
    PRODUCT_UNAVAILABLE(HttpStatus.CONFLICT),
    PRICE_CHANGED(HttpStatus.CONFLICT),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
    CASH_SHIFT_CLOSED(HttpStatus.CONFLICT),
    CASH_SHIFT_ALREADY_OPEN(HttpStatus.CONFLICT),
    CASH_SHIFT_INVALID_STATE(HttpStatus.CONFLICT),
    CASH_REASON_REQUIRED(HttpStatus.CONFLICT),
    VNPAY_NOT_CONFIGURED(HttpStatus.CONFLICT),
    PAYMENT_NOT_PENDING(HttpStatus.CONFLICT),
    PAYMENT_GATEWAY_ERROR(HttpStatus.BAD_GATEWAY),
    REFUND_IN_PROGRESS(HttpStatus.CONFLICT),
    REFUND_EXCEEDS(HttpStatus.CONFLICT),
    REFUND_INVALID(HttpStatus.CONFLICT),
    DISCOUNT_INVALID(HttpStatus.CONFLICT);

    private final HttpStatus status;
}

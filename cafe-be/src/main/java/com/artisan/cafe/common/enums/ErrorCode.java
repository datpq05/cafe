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
    TABLE_UNAVAILABLE(HttpStatus.CONFLICT);

    private final HttpStatus status;
}

package com.artisan.cafe.configuration;

import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Tham số MVC bắt buộc khóa và xác định phạm vi của yêu cầu ghi. */
@Getter
@AllArgsConstructor
public final class IdempotencyRequest {

    public static final String HEADER = "Idempotency-Key";

    private final UUID key;
    private final String actor;
    private final String endpoint;
    private final byte[] body;
    private final String query;
}

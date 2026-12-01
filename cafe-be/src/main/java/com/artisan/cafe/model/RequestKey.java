package com.artisan.cafe.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** Kết quả JSON đã ghi của một request_keys, đọc qua truy vấn khóa hàng. */
@Getter
@AllArgsConstructor
public class RequestKey {

    private final String bodyHash;
    private final int status;
    private final String response;
}

package com.artisan.cafe.common.error;

import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ApiError {

    private final String code;
    private final String message;
    /** Lỗi theo từng trường, rỗng nếu không phải lỗi nhập liệu. */
    private final Map<String, String> fields;

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Map.of());
    }
}

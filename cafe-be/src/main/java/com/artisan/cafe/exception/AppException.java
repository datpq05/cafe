package com.artisan.cafe.exception;

import com.artisan.cafe.common.enums.ErrorCode;
import java.util.Map;
import lombok.Getter;

@Getter
public class AppException extends RuntimeException {

    private final ErrorCode code;
    private final Map<String, String> fields;

    public AppException(ErrorCode code, String message) {
        this(code, message, Map.of());
    }

    public AppException(ErrorCode code, String message, Map<String, String> fields) {
        super(message);
        this.code = code;
        this.fields = fields == null ? Map.of() : Map.copyOf(fields);
    }
}

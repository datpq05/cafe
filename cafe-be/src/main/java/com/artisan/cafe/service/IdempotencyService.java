package com.artisan.cafe.service;

import com.artisan.cafe.configuration.IdempotencyRequest;
import org.springframework.http.ResponseEntity;

public interface IdempotencyService {

    /**
     * Kiểm quyền nghiệp vụ hiện tại trên mọi yêu cầu, kể cả phát lại. Callback kiểm quyền chỉ đọc
     * và có thể được gọi lại sau khi chờ khóa. Callback ghi phải tham gia giao dịch này;
     * kết quả 4xx có thể lưu phải được trả trước khi ghi nghiệp vụ.
     */
    ResponseEntity<?> execute(IdempotencyRequest request, Runnable authorize, Operation operation) throws Throwable;

    @FunctionalInterface
    interface Operation {
        ResponseEntity<?> run() throws Throwable;
    }
}

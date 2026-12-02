package com.artisan.cafe.exception;

import com.artisan.cafe.dto.response.ApiError;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import jakarta.servlet.http.HttpServletRequest;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final DbErrorTranslator dbErrors;

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError> uploadTooLarge(HttpServletRequest request) {
        if ("/api/admin/media".equals(request.getRequestURI())) {
            return status(HttpStatus.PAYLOAD_TOO_LARGE, "MEDIA_TOO_LARGE", "Ảnh vượt quá giới hạn cho phép");
        }
        return status(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE", "Tệp vượt quá giới hạn cho phép");
    }

    @ExceptionHandler(AppException.class)
    ResponseEntity<ApiError> applicationError(AppException e) {
        if (!e.getFields().isEmpty()) {
            return ResponseEntity.status(e.getCode().getStatus())
                    .body(new ApiError(e.getCode().name(), e.getMessage(), e.getFields()));
        }
        return status(e.getCode().getStatus(), e.getCode().name(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalid(MethodArgumentNotValidException e) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT", "Dữ liệu chưa hợp lệ", fields));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> unreadable(Exception e) {
        return status(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Không đọc được dữ liệu gửi lên");
    }

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<ApiError> notFound(NotFoundException e) {
        return status(HttpStatus.NOT_FOUND, "NOT_FOUND", e.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> unauthenticated(AuthenticationException e) {
        return status(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", e.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> denied(AccessDeniedException e) {
        return status(HttpStatus.FORBIDDEN, "PERMISSION_DENIED", "Không có quyền thực hiện");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> other(Exception e) {
        if (e instanceof ErrorResponse web) {
            return ResponseEntity.status(web.getStatusCode()).body(ApiError.of("REQUEST_ERROR", "Yêu cầu không hợp lệ"));
        }
        return dbErrors.translate(e).orElseGet(() -> {
            log.error("Lỗi chưa xử lý", e);
            return status(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "Có lỗi xảy ra, hãy thử lại");
        });
    }

    private ResponseEntity<ApiError> status(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(ApiError.of(code, message));
    }
}

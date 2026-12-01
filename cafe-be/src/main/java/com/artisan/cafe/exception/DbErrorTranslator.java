package com.artisan.cafe.exception;

import com.artisan.cafe.dto.response.ApiError;
import java.sql.SQLException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Đổi lỗi PostgreSQL sang lỗi nghiệp vụ; không để lộ câu lệnh SQL. */
@Component
public class DbErrorTranslator {

    /** Lỗi quy tắc trong migration có dạng "MÃ_LỖI: diễn giải", driver thêm tiền tố "ERROR: ". */
    private static final Pattern RULE = Pattern.compile("^(?:ERROR: )?([A-Z][A-Z_]+): ([^\\n\\r]+)");

    public Optional<ResponseEntity<ApiError>> translate(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return response(sql);
            }
        }
        return Optional.empty();
    }

    private Optional<ResponseEntity<ApiError>> response(SQLException sql) {
        String state = sql.getSQLState();
        if (state.equals("P0001")) {
            Matcher m = RULE.matcher(sql.getMessage());
            if (m.find()) {
                HttpStatus status = m.group(1).equals("PERMISSION_DENIED") ? HttpStatus.FORBIDDEN : HttpStatus.CONFLICT;
                return Optional.of(body(status, m.group(1), m.group(2)));
            }
        }
        return Optional.ofNullable(switch (state) {
            case "23505" -> body(HttpStatus.CONFLICT, "DUPLICATE", "Dữ liệu đã tồn tại");
            case "23503", "23514", "23502", "23P01" -> body(HttpStatus.CONFLICT, "CONSTRAINT", "Dữ liệu không thỏa ràng buộc");
            case "42501" -> body(HttpStatus.FORBIDDEN, "PERMISSION_DENIED", "Không có quyền với dữ liệu này");
            case "40001", "40P01" -> body(HttpStatus.CONFLICT, "RETRY", "Dữ liệu đang được thao tác, hãy thử lại");
            default -> null;
        });
    }

    private ResponseEntity<ApiError> body(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(ApiError.of(code, message));
    }
}

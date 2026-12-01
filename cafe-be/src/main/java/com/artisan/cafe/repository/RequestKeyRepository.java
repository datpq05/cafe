package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.model.RequestKey;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RequestKeyRepository {

    private final JdbcClient jdbc;

    public boolean claim(UUID key, String actor, String endpoint, String hash) {
        String priorTimeout = jdbc.sql("SELECT current_setting('lock_timeout')").query(String.class).single();
        setLocalLockTimeout("5s");
        boolean claimed;
        try {
            claimed = request("""
                    INSERT INTO request_keys (key, actor, endpoint, body_hash) VALUES (:key, :actor, :endpoint, :hash)
                    ON CONFLICT (key, actor, endpoint) DO NOTHING
                    """, key, actor, endpoint).param("hash", hash).update() == 1;
        } catch (DataAccessException e) {
            // PostgreSQL đã hủy giao dịch sau lock_timeout; Spring sẽ rollback.
            if (e.getMostSpecificCause() instanceof SQLException sql && "55P03".equals(sql.getSQLState())) {
                throw new AppException(ErrorCode.IDEMPOTENCY_IN_PROGRESS, "Yêu cầu đang được xử lý, vui lòng thử lại");
            }
            throw e;
        }
        setLocalLockTimeout(priorTimeout);
        return claimed;
    }

    private void setLocalLockTimeout(String timeout) {
        jdbc.sql("SELECT set_config('lock_timeout', :timeout, true)").param("timeout", timeout)
                .query(String.class).single();
    }

    public Optional<RequestKey> find(UUID key, String actor, String endpoint) {
        return request("""
                SELECT body_hash, status, response::text FROM request_keys
                WHERE key = :key AND actor = :actor AND endpoint = :endpoint
                """, key, actor, endpoint)
                .query((row, i) -> new RequestKey(row.getString(1), row.getInt(2), row.getString(3)))
                .optional();
    }

    public void complete(UUID key, String actor, String endpoint, int status, String response) {
        request("""
                UPDATE request_keys SET status = :status, response = CAST(:response AS jsonb)
                WHERE key = :key AND actor = :actor AND endpoint = :endpoint
                """, key, actor, endpoint).param("status", status).param("response", response).update();
    }

    private JdbcClient.StatementSpec request(String sql, UUID key, String actor, String endpoint) {
        return jdbc.sql(sql).param("key", key).param("actor", actor).param("endpoint", endpoint);
    }
}

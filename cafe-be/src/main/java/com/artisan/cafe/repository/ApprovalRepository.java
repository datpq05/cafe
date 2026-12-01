package com.artisan.cafe.repository;

import com.artisan.cafe.model.ApprovalToken;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ApprovalRepository {

    private final JdbcClient jdbc;

    public void lockPinAttempts(String code) {
        jdbc.sql("SELECT 1 FROM pg_advisory_xact_lock(hashtextextended('approval-pin:' || :code, 0))")
                .param("code", code).query(Integer.class).single();
    }

    public Optional<ApproverPin> lockPin(String code) {
        return jdbc.sql("""
                WITH employee AS MATERIALIZED (
                    SELECT id, pin_hash, pin_locked_until FROM employees
                    WHERE code = :code AND status = 'ACTIVE' AND pin_hash IS NOT NULL
                    FOR NO KEY UPDATE
                )
                SELECT id, pin_hash, coalesce(pin_locked_until > clock_timestamp(), false) FROM employee
                """).param("code", code)
                .query((row, i) -> new ApproverPin(row.getLong(1), row.getString(2), row.getBoolean(3)))
                .optional();
    }

    public void savePinAttempts(Long employeeId, int failures, OffsetDateTime lockedUntil) {
        jdbc.sql("""
                UPDATE employees SET failed_pins = :failures, pin_locked_until = :lockedUntil
                WHERE id = :id AND (failed_pins, pin_locked_until) IS DISTINCT FROM (:failures, :lockedUntil)
                """).param("id", employeeId, Types.BIGINT).param("failures", failures)
                .param("lockedUntil", lockedUntil, Types.TIMESTAMP_WITH_TIMEZONE).update();
    }

    public Optional<ApprovalToken> issue(long approver, long requester, String permission, String target) {
        return jdbc.sql("""
                INSERT INTO approval_tokens (approver_id, requester_id, permission_code, target, expires_at)
                SELECT :approver, :requester, :permission, :target, clock_timestamp() + interval '2 minutes'
                WHERE :approver <> :requester AND has_permission(:approver, :permission)
                RETURNING id, approver_id
                """).param("approver", approver).param("requester", requester)
                .param("permission", permission).param("target", target)
                .query(ApprovalRepository::token).optional();
    }

    public Optional<ApprovalToken> consume(UUID token, long requester, String permission, String target) {
        // Chốt giờ hiệu lực sau khi giữ khóa; token có thể hết hạn trong lúc chờ giao dịch trước.
        return jdbc.sql("""
                WITH locked AS MATERIALIZED (
                    SELECT id FROM approval_tokens
                    WHERE id = :token AND requester_id = :requester AND permission_code = :permission
                        AND target = :target AND used_at IS NULL
                    FOR UPDATE
                ), checked AS MATERIALIZED (
                    SELECT id, clock_timestamp() AS checked_at FROM locked
                )
                UPDATE approval_tokens AS approval
                SET used_at = checked.checked_at
                FROM checked
                WHERE approval.id = checked.id AND approval.used_at IS NULL AND approval.expires_at > checked.checked_at
                    AND has_permission(approval.approver_id, :permission)
                RETURNING approval.id, approval.approver_id
                """).param("token", token).param("requester", requester)
                .param("permission", permission).param("target", target)
                .query(ApprovalRepository::token).optional();
    }

    private static ApprovalToken token(ResultSet row, int i) throws SQLException {
        return new ApprovalToken(row.getObject("id", UUID.class), row.getLong("approver_id"));
    }

    @Getter
    @AllArgsConstructor
    public static final class ApproverPin {

        private final long employeeId;
        private final String hash;
        private final boolean locked;
    }
}

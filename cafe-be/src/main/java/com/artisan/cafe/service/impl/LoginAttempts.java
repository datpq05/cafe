package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.LoginAttemptResult;
import java.time.OffsetDateTime;
import java.util.concurrent.TimeUnit;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class LoginAttempts {

    // Byte NUL tách khóa PIN khỏi tên đăng nhập hợp lệ.
    private static final String PIN_KEY_PREFIX = "00";

    private final JdbcClient jdbc;

    // Chốt bộ đếm trước khi AuthService trả lỗi xác thực cho bên gọi.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public LoginAttemptResult record(long employeeId, String passwordHash, boolean matches) {
        // Lấy giờ sau khi giữ khóa hàng, để thời gian đợi không làm ngắn thời gian khóa đăng nhập.
        var locked = jdbc.sql("""
                WITH account AS MATERIALIZED (
                    SELECT id, failed_logins, login_locked_until, last_failed_login_at
                      FROM employees
                     WHERE id = :id AND status = 'ACTIVE' AND password_hash = :hash
                     FOR NO KEY UPDATE
                ), attempt AS MATERIALIZED (
                    SELECT account.id, next_state.*
                      FROM account
                      CROSS JOIN LATERAL next_login_attempt(account.failed_logins, account.login_locked_until,
                          account.last_failed_login_at, clock_timestamp(), :matches) AS next_state
                ), updated AS (
                    UPDATE employees e
                       SET failed_logins = attempt.failed_logins,
                           login_locked_until = attempt.login_locked_until,
                           last_failed_login_at = attempt.last_failed_login_at
                      FROM attempt
                     WHERE e.id = attempt.id AND NOT attempt.already_locked
                    RETURNING e.login_locked_until IS NOT NULL AS locked
                )
                SELECT locked FROM updated
                UNION ALL
                SELECT true FROM attempt WHERE already_locked
                """)
                .param("id", employeeId).param("hash", passwordHash).param("matches", matches)
                .query(Boolean.class).optional();
        if (locked.orElse(false)) {
            return LoginAttemptResult.LOCKED;
        }
        return locked.isPresent() && matches ? LoginAttemptResult.ACCEPTED : LoginAttemptResult.REJECTED;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public LoginAttemptResult recordUnknown(String username) {
        return recordFailure(username, "").getLockedUntil() == null ? LoginAttemptResult.REJECTED : LoginAttemptResult.LOCKED;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public FailedAttempt recordPinFailure(String employeeCode) {
        return recordFailure(employeeCode, PIN_KEY_PREFIX);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void resetPinFailures(String employeeCode) {
        jdbc.sql("""
                DELETE FROM unknown_login_attempts
                WHERE username_key = encode(sha256(decode(:prefix, 'hex') || convert_to(:code, 'UTF8')), 'hex')
                """).param("code", employeeCode).param("prefix", PIN_KEY_PREFIX).update();
    }

    private FailedAttempt recordFailure(String identity, String prefix) {
        return jdbc.sql("""
                INSERT INTO unknown_login_attempts AS attempts
                    (username_key, failed_logins, login_locked_until, last_failed_login_at)
                SELECT encode(sha256(decode(:prefix, 'hex') || convert_to(:identity, 'UTF8')), 'hex'),
                       failed_logins, login_locked_until, last_failed_login_at
                  FROM next_login_attempt(0, NULL, NULL, clock_timestamp(), false)
                ON CONFLICT (username_key) DO UPDATE
                   SET (failed_logins, login_locked_until, last_failed_login_at) = (
                       SELECT failed_logins, login_locked_until, last_failed_login_at
                         FROM next_login_attempt(attempts.failed_logins, attempts.login_locked_until,
                             attempts.last_failed_login_at, clock_timestamp(), false)
                   )
                RETURNING failed_logins, login_locked_until
                """).param("identity", identity).param("prefix", prefix)
                .query((row, i) -> new FailedAttempt(row.getInt(1), row.getObject(2, OffsetDateTime.class))).single();
    }

    @Getter
    @AllArgsConstructor
    public static final class FailedAttempt {

        private final int count;
        private final OffsetDateTime lockedUntil;
    }

    @Scheduled(fixedDelay = 15, initialDelay = 15, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public void purgeAbandonedUsernames() {
        jdbc.sql("""
                DELETE FROM unknown_login_attempts
                 WHERE last_failed_login_at < statement_timestamp() - interval '24 hours'
                   AND (login_locked_until IS NULL OR login_locked_until <= statement_timestamp())
                """).update();
    }
}

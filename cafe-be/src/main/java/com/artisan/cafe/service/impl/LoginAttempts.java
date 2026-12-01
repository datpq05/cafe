package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.LoginAttemptResult;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class LoginAttempts {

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
        boolean locked = jdbc.sql("""
                INSERT INTO unknown_login_attempts AS attempts
                    (username_key, failed_logins, login_locked_until, last_failed_login_at)
                SELECT encode(sha256(convert_to(:username, 'UTF8')), 'hex'),
                       failed_logins, login_locked_until, last_failed_login_at
                  FROM next_login_attempt(0, NULL, NULL, clock_timestamp(), false)
                ON CONFLICT (username_key) DO UPDATE
                   SET (failed_logins, login_locked_until, last_failed_login_at) = (
                       SELECT failed_logins, login_locked_until, last_failed_login_at
                         FROM next_login_attempt(attempts.failed_logins, attempts.login_locked_until,
                             attempts.last_failed_login_at, clock_timestamp(), false)
                   )
                RETURNING login_locked_until IS NOT NULL
                """).param("username", username)
                .query(Boolean.class).single();
        return locked ? LoginAttemptResult.LOCKED : LoginAttemptResult.REJECTED;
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

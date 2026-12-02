package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.LoginAttemptResult;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class OtpAttempts {

    private final JdbcClient jdbc;

    public long countRecentOtps(String phone) {
        return jdbc.sql("""
                        SELECT count(*) FROM otp_codes
                        WHERE phone = :phone AND created_at >= now() - interval '10 minutes'""")
                .param("phone", phone)
                .query(Long.class).single();
    }

    public long countRecentOtpsForEmail(String email) {
        return jdbc.sql("""
                SELECT count(*) FROM otp_codes
                WHERE lower(email) = lower(:email) AND created_at >= now() - interval '10 minutes'""")
                .param("email", email).query(Long.class).single();
    }

    public long countRecentOtpsForIp(String ip) {
        return jdbc.sql("""
                SELECT count(*) FROM otp_codes
                WHERE request_ip = nullif(:ip, '')::inet AND created_at >= now() - interval '1 hour'""")
                .param("ip", ip).query(Long.class).single();
    }

    public void lockEmailOtpLimits(String phone, String email, String ip) {
        jdbc.sql("""
                SELECT pg_advisory_xact_lock(hashtextextended(key, 0))
                FROM (SELECT unnest(ARRAY[cast(:phoneKey AS text), cast(:emailKey AS text), cast(:ipKey AS text)]) AS key
                      ORDER BY key) keys""")
                .param("phoneKey", "otp-phone:" + phone).param("emailKey", "otp-email:" + email)
                .param("ipKey", "otp-ip:" + ip)
                .query((rs, row) -> 1).list();
    }

    public long saveEmailOtp(String phone, String email, String codeHash, String purpose,
                             OffsetDateTime expiresAt, String ip, String name, String passwordHash) {
        return jdbc.sql("""
                INSERT INTO otp_codes (phone, email, code_hash, purpose, expires_at, request_ip,
                                       registration_name, registration_password_hash)
                VALUES (:phone, :email, :hash, :purpose, :expiresAt, nullif(:ip, '')::inet, :name, :passwordHash)
                RETURNING id""")
                .param("phone", phone).param("email", email).param("hash", codeHash)
                .param("purpose", purpose).param("expiresAt", expiresAt).param("ip", ip == null ? "" : ip)
                .param("name", name).param("passwordHash", passwordHash).query(Long.class).single();
    }

    public void invalidateOtp(long id) {
        jdbc.sql("""
                UPDATE otp_codes SET consumed_at = clock_timestamp(), registration_password_hash = NULL,
                                     code_hash = 'FAILED:' || substring(code_hash from 9)
                WHERE id = :id AND consumed_at IS NULL""")
                .param("id", id).update();
    }

    public void publishEmailOtp(long id, String phone, String purpose) {
        jdbc.sql("""
                UPDATE otp_codes SET consumed_at = clock_timestamp(), registration_password_hash = NULL
                WHERE phone = :phone AND purpose = :purpose AND id < :id AND consumed_at IS NULL
                  AND code_hash NOT LIKE 'PENDING:%' AND code_hash NOT LIKE 'FAILED:%'""")
                .param("phone", phone).param("purpose", purpose).param("id", id).update();
        jdbc.sql("""
                UPDATE otp_codes SET code_hash = substring(code_hash from 9),
                    consumed_at = CASE WHEN EXISTS (
                        SELECT 1 FROM otp_codes newer WHERE newer.phone = :phone AND newer.purpose = :purpose
                          AND newer.id > :id AND newer.code_hash NOT LIKE 'PENDING:%'
                          AND newer.code_hash NOT LIKE 'FAILED:%'
                    ) THEN clock_timestamp() ELSE NULL END,
                    registration_password_hash = CASE WHEN EXISTS (
                        SELECT 1 FROM otp_codes newer WHERE newer.phone = :phone AND newer.purpose = :purpose
                          AND newer.id > :id AND newer.code_hash NOT LIKE 'PENDING:%'
                          AND newer.code_hash NOT LIKE 'FAILED:%'
                    ) THEN NULL ELSE registration_password_hash END
                WHERE id = :id AND code_hash LIKE 'PENDING:%'""")
                .param("id", id).param("phone", phone).param("purpose", purpose).update();
    }

    public Optional<RegistrationOtp> registrationDetails(long id) {
        return jdbc.sql("SELECT email, registration_name, registration_password_hash FROM otp_codes WHERE id = :id")
                .param("id", id).query((rs, n) -> new RegistrationOtp(rs.getString(1), rs.getString(2), rs.getString(3)))
                .optional();
    }

    public record RegistrationOtp(String email, String name, String passwordHash) {}

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveOtp(String phone, String codeHash, String purpose, OffsetDateTime expiresAt, String ip, int maxPerIp) {
        lockEmailOtpLimits(phone, "", ip);
        if (countRecentOtps(phone) >= 3 || countRecentOtpsForIp(ip) >= maxPerIp) {
            throw new com.artisan.cafe.exception.AppException(com.artisan.cafe.common.enums.ErrorCode.OTP_RATE_LIMITED,
                    "Bạn đã yêu cầu OTP quá số lần cho phép");
        }
        jdbc.sql("""
                        INSERT INTO otp_codes (phone, code_hash, purpose, expires_at, request_ip)
                        VALUES (:phone, :hash, :purpose, :expiresAt, nullif(:ip, '')::inet)""")
                .param("phone", phone)
                .param("hash", codeHash)
                .param("purpose", purpose)
                .param("expiresAt", expiresAt)
                .param("ip", ip == null ? "" : ip)
                .update();
    }

    public Optional<OtpRow> findLatestActiveOtp(String phone, String purpose) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, code_hash, attempts, expires_at, consumed_at
                FROM otp_codes
                WHERE id = (SELECT id FROM otp_codes WHERE phone = :phone
                AND code_hash NOT LIKE 'PENDING:%' AND code_hash NOT LIKE 'FAILED:%'
                """);
        if (purpose != null) {
            sql.append(" AND purpose = :purpose");
        }
        sql.append("""
                 ORDER BY created_at DESC, id DESC LIMIT 1)
                 AND consumed_at IS NULL AND expires_at > clock_timestamp() AND attempts < 5
                """);
        var spec = jdbc.sql(sql.toString()).param("phone", phone);
        if (purpose != null) {
            spec = spec.param("purpose", purpose);
        }
        return spec.query(OtpAttempts::mapOtp).optional();
    }

    /** Mã đúng được tiêu thụ cùng giao dịch với thay đổi tài khoản. */
    public boolean consumeOtp(long otpId) {
        return jdbc.sql("""
                UPDATE otp_codes SET consumed_at = clock_timestamp(), registration_password_hash = NULL
                WHERE id = :id AND consumed_at IS NULL
                  AND expires_at > clock_timestamp() AND attempts < 5
                """).param("id", otpId).update() == 1;
    }

    /** Cập nhật số lần thử OTP trong transaction riêng để không bị rollback khi xác thực thất bại. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recordAttempt(long otpId, boolean matches) {
        return jdbc.sql("""
                        WITH target AS MATERIALIZED (
                            SELECT id, attempts, expires_at, consumed_at
                            FROM otp_codes
                            WHERE id = :id
                            FOR UPDATE
                        ), updated AS (
                            UPDATE otp_codes o
                            SET attempts = CASE WHEN :matches THEN o.attempts ELSE least(o.attempts + 1, 5) END,
                                consumed_at = CASE WHEN :matches THEN clock_timestamp() ELSE NULL END,
                                registration_password_hash = CASE WHEN :matches OR o.attempts = 4
                                                                  THEN NULL ELSE o.registration_password_hash END
                            FROM target t
                            WHERE o.id = t.id
                              AND t.consumed_at IS NULL
                              AND t.expires_at > clock_timestamp()
                              AND t.attempts < 5
                            RETURNING o.consumed_at IS NOT NULL AS ok
                        )
                        SELECT coalesce((SELECT ok FROM updated), false)""")
                .param("id", otpId)
                .param("matches", matches)
                .query(Boolean.class).single();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public LoginAttemptResult recordPasswordAttempt(long customerId, String passwordHash, boolean matches) {
        var locked = jdbc.sql("""
                WITH account AS MATERIALIZED (
                    SELECT id, failed_logins, login_locked_until, last_failed_login_at
                    FROM customers
                    WHERE id = :id AND is_active AND password_hash = :hash
                    FOR NO KEY UPDATE
                ), attempt AS MATERIALIZED (
                    SELECT account.id, next_state.*
                    FROM account
                    CROSS JOIN LATERAL next_login_attempt(account.failed_logins, account.login_locked_until,
                        account.last_failed_login_at, clock_timestamp(), :matches) AS next_state
                ), updated AS (
                    UPDATE customers c
                    SET failed_logins = attempt.failed_logins,
                        login_locked_until = attempt.login_locked_until,
                        last_failed_login_at = attempt.last_failed_login_at
                    FROM attempt
                    WHERE c.id = attempt.id AND NOT attempt.already_locked
                    RETURNING c.login_locked_until IS NOT NULL AS locked
                )
                SELECT locked FROM updated
                UNION ALL
                SELECT true FROM attempt WHERE already_locked""")
                .param("id", customerId)
                .param("hash", passwordHash)
                .param("matches", matches)
                .query(Boolean.class).optional();
        if (locked.orElse(false)) {
            return LoginAttemptResult.LOCKED;
        }
        return locked.isPresent() && matches ? LoginAttemptResult.ACCEPTED : LoginAttemptResult.REJECTED;
    }

    public void resetLock(long customerId) {
        jdbc.sql("""
                UPDATE customers
                SET failed_logins = 0, login_locked_until = NULL, last_failed_login_at = NULL
                WHERE id = :id""")
                .param("id", customerId).update();
    }

    public TierInfo tierForSpent(long totalSpent) {
        return jdbc.sql("""
                        SELECT id, code, name, min_spent, discount_percent
                        FROM membership_tiers
                        WHERE min_spent <= :spent
                        ORDER BY min_spent DESC
                        LIMIT 1""")
                .param("spent", totalSpent)
                .query((rs, i) -> new TierInfo(
                        rs.getLong("id"),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getLong("min_spent"),
                        rs.getInt("discount_percent")))
                .single();
    }

    public void enrichProfileTier(CustomerProfileResponse profile) {
        TierInfo tier = tierForSpent(profile.getTotalSpent());
        profile.setTierCode(tier.code());
        profile.setTierName(tier.name());
        profile.setTierDiscountPercent(tier.discountPercent());
    }

    private static OtpRow mapOtp(ResultSet rs, int rowNum) throws SQLException {
        return new OtpRow(
                rs.getLong("id"),
                rs.getString("code_hash"),
                rs.getInt("attempts"),
                rs.getObject("expires_at", OffsetDateTime.class));
    }

    public static final class OtpRow {
        private final long id;
        private final String codeHash;
        private final int attempts;
        private final OffsetDateTime expiresAt;

        public OtpRow(long id, String codeHash, int attempts, OffsetDateTime expiresAt) {
            this.id = id;
            this.codeHash = codeHash;
            this.attempts = attempts;
            this.expiresAt = expiresAt;
        }

        public long id() {
            return id;
        }

        public String codeHash() {
            return codeHash;
        }

        public int attempts() {
            return attempts;
        }

        public OffsetDateTime expiresAt() {
            return expiresAt;
        }
    }

    public static final class TierInfo {
        private final long id;
        private final String code;
        private final String name;
        private final long minSpent;
        private final int discountPercent;

        public TierInfo(long id, String code, String name, long minSpent, int discountPercent) {
            this.id = id;
            this.code = code;
            this.name = name;
            this.minSpent = minSpent;
            this.discountPercent = discountPercent;
        }

        public long id() {
            return id;
        }

        public String code() {
            return code;
        }

        public String name() {
            return name;
        }

        public long minSpent() {
            return minSpent;
        }

        public int discountPercent() {
            return discountPercent;
        }
    }
}

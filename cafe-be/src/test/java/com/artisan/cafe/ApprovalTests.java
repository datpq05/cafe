package com.artisan.cafe;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.CustomerAuthentication;
import com.artisan.cafe.configuration.StaffAuthentication;
import com.artisan.cafe.controller.ApprovalController;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.service.ApprovalService;
import com.artisan.cafe.support.Fixtures;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(ApprovalTests.LegacyApprovalTestController.class)
class ApprovalTests extends IntegrationTestBase {

    // Route dành riêng cho kiểm thử service lịch sử, không có trong ứng dụng.
    @RestController
    @RequestMapping("/api/pos/test-legacy-approvals")
    static class LegacyApprovalTestController extends ApprovalController {
        LegacyApprovalTestController(ApprovalService service) {
            super(service);
        }
    }

    private static final String PERMISSION = "ORDER_CANCEL";
    private static final String TARGET = "order-item:42";

    @Autowired
    ApprovalService approvals;
    @Autowired
    PlatformTransactionManager transactionManager;
    @Autowired
    JdbcClient app;

    private TransactionTemplate transaction;
    private TransactionTemplate ownerTransaction;
    private JdbcClient owner;
    private String requesterToken;
    private String approverCode;
    private String requesterCode;
    private String pin;
    private long requesterId;
    private long approverId;
    private long anotherRequesterId;

    @BeforeEach
    void setUpEmployees() throws Exception {
        transaction = new TransactionTemplate(transactionManager);
        var ds = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        ownerTransaction = new TransactionTemplate(new DataSourceTransactionManager(ds));
        owner = JdbcClient.create(ds);
        var fixtures = new Fixtures(ds, encoder, mvc, json);
        requesterCode = Fixtures.unique("cashier");
        approverCode = Fixtures.unique("manager");
        pin = Integer.toString(ThreadLocalRandom.current().nextInt(100_000, 1_000_000));
        requesterId = fixtures.employee(requesterCode, requesterCode, PASSWORD, pin, "CASHIER");
        approverId = fixtures.employee(approverCode, approverCode, PASSWORD, pin, "MANAGER");
        anotherRequesterId = fixtures.employee(Fixtures.unique("cashier"), Fixtures.unique("user"),
                PASSWORD, null, "CASHIER");
        requesterToken = fixtures.token(requesterCode, PASSWORD);
    }

    @Test
    void chiNhanVienDaDangNhapMoiXinDuyet() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/pos/approvals']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/me/pin']").doesNotExist());
        mvc.perform(post("/api/pos/approvals").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/pos/approvals").header("Authorization", requesterToken)
                        .contentType(MediaType.APPLICATION_JSON).content(issueBody(approverCode, pin, PERMISSION, TARGET)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/pos/test-legacy-approvals").with(authentication(new CustomerAuthentication(requesterId)))
                        .contentType(MediaType.APPLICATION_JSON).content(issueBody(approverCode, pin, PERMISSION, TARGET)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
        issue(approverCode, pin, "", TARGET).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void chiNguoiKhacCoQuyenTrucTiepMoiDuocDuyet() throws Exception {
        issue(approverCode, pin, "USER_MANAGE", TARGET).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APPROVAL_INVALID"));
        issue(requesterCode, pin, "ORDER_CREATE", TARGET).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APPROVAL_INVALID"));
        assertThat(newToken()).isNotNull();
    }

    @Test
    void ganRequesterQuyenDichVaHanHaiPhut() throws Exception {
        var before = databaseTime();
        UUID token = newToken();
        var after = databaseTime();
        var expires = owner.sql("SELECT expires_at FROM approval_tokens WHERE id = ?")
                .param(token).query(OffsetDateTime.class).single();
        assertThat(expires).isBetween(before.plusMinutes(2), after.plusMinutes(2));
        assertInvalid(token, anotherRequesterId, PERMISSION, TARGET);
        assertInvalid(token, requesterId, "ORDER_REFUND", TARGET);
        assertInvalid(token, requesterId, PERMISSION, "order-item:43");
        assertThat(consume(token, requesterId, PERMISSION, TARGET)).isEqualTo(approverId);
        assertInvalid(token, requesterId, PERMISSION, TARGET);
    }

    @Test
    void tuChoiTokenHetHan() throws Exception {
        UUID token = newToken();
        owner.sql("UPDATE approval_tokens SET expires_at = clock_timestamp() WHERE id = ?").param(token).update();
        assertInvalid(token, requesterId, PERMISSION, TARGET);
    }

    @Test
    void rollbackChoPhepDungLaiToken() throws Exception {
        UUID token = newToken();
        asRequester(requesterId, () -> transaction.executeWithoutResult(state -> {
            assertThat(approvals.consume(token, PERMISSION, TARGET)).isEqualTo(approverId);
            state.setRollbackOnly();
        }));
        assertThat(consume(token, requesterId, PERMISSION, TARGET)).isEqualTo(approverId);
    }

    @Test
    void haiKetNoiDungCungTokenChiMotThanhCong() throws Exception {
        UUID token = newToken();
        var firstUsedToken = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            try {
                var first = workers.submit(() -> asRequester(requesterId, () -> transaction.execute(state -> {
                    int pid = app.sql("SELECT pg_backend_pid()").query(Integer.class).single();
                    assertThat(approvals.consume(token, PERMISSION, TARGET)).isEqualTo(approverId);
                    firstUsedToken.countDown();
                    awaitRelease(releaseFirst);
                    return pid;
                })));
                assertThat(firstUsedToken.await(5, TimeUnit.SECONDS)).isTrue();
                var second = workers.submit(() -> {
                    assertInvalid(token, requesterId, PERMISSION, TARGET);
                    return true;
                });
                awaitApprovalLock();
                releaseFirst.countDown();
                assertThat(first.get(5, TimeUnit.SECONDS)).isPositive();
                assertThat(second.get(5, TimeUnit.SECONDS)).isTrue();
            } finally {
                releaseFirst.countDown();
            }
        }
    }

    @Test
    void tuChoiTokenHetHanTrongLucChoKhoaHang() throws Exception {
        UUID token = newToken();
        var expiresAt = owner.sql("""
                UPDATE approval_tokens SET expires_at = clock_timestamp() + interval '3 seconds'
                WHERE id = ? RETURNING expires_at
                """).param(token).query(OffsetDateTime.class).single();
        var release = new CountDownLatch(1);
        var locked = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            try {
                var lock = workers.submit(() -> ownerTransaction.executeWithoutResult(state -> {
                    owner.sql("SELECT id FROM approval_tokens WHERE id = ? FOR UPDATE")
                            .param(token).query(UUID.class).single();
                    locked.countDown();
                    awaitRelease(release);
                }));
                assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
                // Giữ token hợp lệ khi truy vấn thứ hai bắt đầu, rồi chờ vượt thời điểm hết hạn trước khi nhả khóa.
                var consume = workers.submit(() -> assertInvalid(token, requesterId, PERMISSION, TARGET));
                awaitApprovalLock();
                assertThat(databaseTime()).isBefore(expiresAt);
                await().atMost(Duration.ofSeconds(5)).until(() -> !databaseTime().isBefore(expiresAt));
                release.countDown();
                lock.get(5, TimeUnit.SECONDS);
                consume.get(5, TimeUnit.SECONDS);
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void khoaNamPhutVaKhongLoMaNhanVienTonTai() throws Exception {
        String unknown = Fixtures.unique("missing");
        OffsetDateTime before = databaseTime();
        for (int attempt = 1; attempt <= 6; attempt++) {
            int expected = attempt < 5 ? 403 : 423;
            var knownResponse = issue(approverCode, "000000", PERMISSION, TARGET)
                    .andExpect(status().is(expected)).andReturn().getResponse();
            var unknownResponse = issue(unknown, "000000", PERMISSION, TARGET)
                    .andExpect(status().is(expected)).andReturn().getResponse();
            assertThat(json.readTree(knownResponse.getContentAsString()))
                    .isEqualTo(json.readTree(unknownResponse.getContentAsString()));
        }
        var lockedUntil = owner.sql("SELECT pin_locked_until FROM employees WHERE id = ?")
                .param(approverId).query(OffsetDateTime.class).single();
        assertThat(lockedUntil).isBetween(before.plusMinutes(5), databaseTime().plusMinutes(5));
        issue(approverCode, pin, PERMISSION, TARGET).andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("PIN_LOCKED"));
        owner.sql("UPDATE employees SET pin_locked_until = clock_timestamp() WHERE id = ?").param(approverId).update();
        assertThat(newToken()).isNotNull();
        assertThat(owner.sql("SELECT failed_pins FROM employees WHERE id = ?")
                .param(approverId).query(Integer.class).single()).isZero();
    }

    @Test
    void maThatVaMaLaCungBatDauDemLaiSauMotNgay() throws Exception {
        String unknown = Fixtures.unique("missing");
        for (int attempt = 1; attempt < 5; attempt++) {
            issue(approverCode, "000000", PERMISSION, TARGET).andExpect(status().isForbidden());
            issue(unknown, "000000", PERMISSION, TARGET).andExpect(status().isForbidden());
        }
        owner.sql("""
                UPDATE unknown_login_attempts SET last_failed_login_at = clock_timestamp() - interval '25 hours'
                WHERE username_key IN (
                    SELECT encode(sha256(decode('00', 'hex') || convert_to(code, 'UTF8')), 'hex')
                    FROM (VALUES (?), (?)) AS codes(code)
                )
                """).params(approverCode, unknown).update();
        issue(approverCode, "000000", PERMISSION, TARGET).andExpect(status().isForbidden());
        issue(unknown, "000000", PERMISSION, TARGET).andExpect(status().isForbidden());
        assertThat(owner.sql("SELECT failed_pins FROM employees WHERE id = ?")
                .param(approverId).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void caMaThatVaMaLaDeuChoCungKhoaTheoMa() throws Exception {
        try (var workers = Executors.newSingleThreadExecutor()) {
            for (String code : List.of(approverCode, Fixtures.unique("missing"))) {
                Future<?> attempt = ownerTransaction.execute(state -> {
                    int pid = owner.sql("SELECT pg_backend_pid()").query(Integer.class).single();
                    owner.sql("""
                            SELECT 1 FROM pg_advisory_xact_lock(hashtextextended('approval-pin:' || ?, 0))
                            """).param(code).query(Integer.class).single();
                    var blocked = workers.submit(() -> issue(code, "000000", PERMISSION, TARGET)
                            .andExpect(status().isForbidden()));
                    await().atMost(Duration.ofSeconds(3)).until(() -> ownerValue("""
                            SELECT EXISTS (SELECT FROM pg_stat_activity
                            WHERE wait_event = 'advisory' AND %d = ANY(pg_blocking_pids(pid)))
                            """.formatted(pid)).equals("t"));
                    return blocked;
                });
                attempt.get(5, TimeUnit.SECONDS);
            }
        }
    }

    private void assertInvalid(UUID token, long employeeId, String permission, String target) {
        assertThatThrownBy(() -> consume(token, employeeId, permission, target))
                .isInstanceOf(AppException.class)
                .extracting("code").isEqualTo(ErrorCode.APPROVAL_INVALID);
    }

    private long consume(UUID token, long employeeId, String permission, String target) {
        return asRequester(employeeId, () -> transaction.execute(state -> approvals.consume(token, permission, target)));
    }

    private <T> T asRequester(long employeeId, Supplier<T> action) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new StaffAuthentication(employeeId, List.of()));
        SecurityContextHolder.setContext(context);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void asRequester(long employeeId, Runnable action) {
        asRequester(employeeId, () -> {
            action.run();
            return null;
        });
    }

    private ResultActions issue(String code, String pin, String permission, String target) throws Exception {
        return mvc.perform(post("/api/pos/test-legacy-approvals").header("Authorization", requesterToken)
                .contentType(MediaType.APPLICATION_JSON).content(issueBody(code, pin, permission, target)));
    }

    private String issueBody(String code, String pin, String permission, String target) {
        return json.writeValueAsString(Map.of("employeeCode", code, "pin", pin, "permission", permission, "target", target));
    }

    private UUID newToken() throws Exception {
        String body = issue(approverCode, pin, PERMISSION, TARGET).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(body).get("approvalToken").asString());
    }

    private OffsetDateTime databaseTime() {
        return owner.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single();
    }

    private void awaitApprovalLock() {
        await().atMost(Duration.ofSeconds(5)).until(() -> owner.sql("""
                SELECT EXISTS (SELECT FROM pg_stat_activity
                    WHERE wait_event_type = 'Lock' AND query LIKE '%approval_tokens%')
                """).query(Boolean.class).single());
    }

    private void awaitRelease(CountDownLatch release) {
        try {
            assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}

package com.artisan.cafe;

import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.configuration.CustomerAuthentication;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.configuration.StaffAuthentication;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.repository.PermissionReader;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.support.Fixtures;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import({IdempotencyTests.TestController.class, IdempotencyTests.TestWrites.class})
class IdempotencyTests extends IntegrationTestBase {

    private static final String PATH = "/test/idempotent-write";
    // Dùng một đường dẫn permitAll cho kiểm thử actor ẩn danh.
    private static final String PUBLIC_PATH = "/swagger-ui/test-idempotent-write";

    @Autowired
    TestWrites writes;

    private String authorization;
    private String name;
    private String key;

    @BeforeEach
    void setUpRequest() throws Exception {
        authorization = token("chu");
        name = Fixtures.unique("idempotent");
        key = UUID.randomUUID().toString();
    }

    @Test
    void khoaBatBuocLaUuidChuan() throws Exception {
        for (String invalid : new String[]{null, "not-a-uuid", "1-1-1-1-1"}) {
            send(invalid, body(name)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        assertThat(categoryCount()).isEqualTo("0");
    }

    @Test
    void phatLaiStatusVaBodyVaTuChoiNoiDungKhac() throws Exception {
        var first = send(key, body(name)).andExpect(status().isCreated()).andReturn().getResponse();
        var replay = send(key, "{\"name\":" + json.writeValueAsString(name) + ",\"tag\":\"test\"}")
                .andExpect(status().isCreated()).andReturn().getResponse();
        assertThat(json.readTree(replay.getContentAsString())).isEqualTo(json.readTree(first.getContentAsString()));

        send(key, body(name + "-changed")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_MISMATCH"));
        assertThat(categoryCount()).isEqualTo("1");
    }

    @Test
    void phatLaiVanKiemTraQuyenHienTai() throws Exception {
        long employee = authorizeEmployeeWithPrivateRole();
        send(key, body(name)).andExpect(status().isCreated());
        revoke(employee);
        send(key, body(name)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
        assertThat(categoryCount()).isEqualTo("1");
    }

    @Test
    void kiemLaiQuyenNeuBiThuHoiTrongLucChoPhatLai() throws Exception {
        long employee = authorizeEmployeeWithPrivateRole();
        writes.holdNextWrite();
        try (var workers = Executors.newFixedThreadPool(2)) {
            try {
                var first = workers.submit(() -> send(key, body(name)).andExpect(status().isCreated()));
                assertThat(writes.awaitWrite()).isTrue();
                var second = workers.submit(() -> send(key, body(name)).andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value("PERMISSION_DENIED")));
                awaitClaimLock();
                revoke(employee);
                writes.releaseWrite();
                first.get(5, TimeUnit.SECONDS);
                second.get(5, TimeUnit.SECONDS);
                assertThat(writes.callCount()).isEqualTo(1);
            } finally {
                writes.releaseWrite();
            }
        }
    }

    @Test
    void cungKhoaDongThoiChiThucThiMotLan() throws Exception {
        writes.holdNextWrite();
        try (var workers = Executors.newFixedThreadPool(2)) {
            try {
                var first = workers.submit(() -> send(key, body(name)).andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString());
                assertThat(writes.awaitWrite()).isTrue();
                var second = workers.submit(() -> send(key, body(name)).andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString());
                awaitClaimLock();
                writes.releaseWrite();
                assertThat(json.readTree(first.get(5, TimeUnit.SECONDS)))
                        .isEqualTo(json.readTree(second.get(5, TimeUnit.SECONDS)));
                assertThat(writes.callCount()).isEqualTo(1);
                assertThat(categoryCount()).isEqualTo("1");
            } finally {
                writes.releaseWrite();
            }
        }
    }

    @Test
    void quaHanChoTra409VaCoTheThuLai() throws Exception {
        writes.holdNextWrite();
        try (var workers = Executors.newSingleThreadExecutor()) {
            try {
                var first = workers.submit(() -> send(key, body(name)).andExpect(status().isCreated()));
                assertThat(writes.awaitWrite()).isTrue();
                send(key, body(name)).andExpect(status().isConflict())
                        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_IN_PROGRESS"));
                assertThat(first.isDone()).isFalse();
                writes.releaseWrite();
                first.get(5, TimeUnit.SECONDS);
                send(key, body(name)).andExpect(status().isCreated());
                assertThat(writes.callCount()).isEqualTo(1);
            } finally {
                writes.releaseWrite();
            }
        }
    }

    @Test
    void loiTamThoiHoanTacCaNghiepVuVaKhoa() throws Exception {
        writes.returnNext(503);
        send(key, body(name)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("TEST_ERROR"));
        assertThat(categoryCount()).isEqualTo("0");
        assertThat(keyCount()).isEqualTo("0");
        send(key, body(name)).andExpect(status().isCreated());
    }

    @Test
    void khongLuuLoi423() throws Exception {
        writes.returnNext(423);
        send(key, body(name)).andExpect(status().is(423));
        assertThat(keyCount()).isEqualTo("0");
        send(key, body(name)).andExpect(status().isCreated());
    }

    @Test
    void luuVaPhatLaiLoiQuyetDinh() throws Exception {
        writes.returnNext(409);
        send(key, body(name)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_ERROR"));
        send(key, body(name)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TEST_ERROR"));
        assertThat(categoryCount()).isEqualTo("0");
        assertThat(keyCount()).isEqualTo("1");
    }

    @Test
    void loiLuuJsonbHoanTacCaNghiepVuVaKhoa() throws Exception {
        writes.returnNext(500);
        send(key, body(name)).andExpect(status().isInternalServerError());
        assertThat(categoryCount()).isEqualTo("0");
        assertThat(keyCount()).isEqualTo("0");
        send(key, body(name)).andExpect(status().isCreated());
    }

    @Test
    void dungDocBodyNgayKhiVuotGioiHanDuKhongCoContentLength() throws Exception {
        int limit = 2 * 1024 * 1024;
        var bytesRead = new AtomicInteger();
        var source = new ByteArrayInputStream(" ".repeat(limit + 4096).getBytes(StandardCharsets.UTF_8));
        var input = new ServletInputStream() {
            @Override
            public int read() {
                int next = source.read();
                if (next >= 0) {
                    bytesRead.incrementAndGet();
                }
                return next;
            }

            @Override
            public int read(byte[] bytes, int offset, int length) {
                int count = source.read(bytes, offset, length);
                if (count > 0) {
                    bytesRead.addAndGet(count);
                }
                return count;
            }

            @Override
            public boolean isFinished() {
                return source.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener listener) {
                throw new UnsupportedOperationException();
            }
        };
        mvc.perform(context -> {
            var request = new MockHttpServletRequest(context, "POST", PATH) {
                @Override
                public ServletInputStream getInputStream() {
                    return input;
                }
            };
            request.setContentType(MediaType.APPLICATION_JSON_VALUE);
            request.addHeader("Authorization", authorization);
            request.addHeader("Idempotency-Key", key);
            assertThat(request.getContentLengthLong()).isEqualTo(-1);
            return request;
        }).andExpect(status().is(413)).andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));
        assertThat(bytesRead.get()).isEqualTo(limit + 1);
        assertThat(keyCount()).isEqualTo("0");
    }

    @Test
    void phanBietNhanVienKhachVaIpCuaKhachAnDanh() throws Exception {
        var staff = authentication(new StaffAuthentication(42L, List.of()));
        var customer = authentication(new CustomerAuthentication(42L));
        for (var actor : List.of(staff, customer)) {
            mvc.perform(post(PUBLIC_PATH).with(actor).header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON).content(body(name))).andExpect(status().isCreated());
        }
        for (String ip : List.of("192.0.2.1", "192.0.2.2", "192.0.2.2")) {
            mvc.perform(post(PUBLIC_PATH).with(request -> {
                request.setRemoteAddr(ip);
                return request;
            }).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body(name)))
                    .andExpect(status().isCreated());
        }
        assertThat(ownerValue("""
                SELECT string_agg(actor, ',' ORDER BY actor) FROM request_keys WHERE key = '%s'
                """.formatted(UUID.fromString(key))))
                .isEqualTo("CUSTOMER:42,GUEST:192.0.2.1,GUEST:192.0.2.2,STAFF:42");
        assertThat(categoryCount()).isEqualTo("4");
    }

    @Test
    void rollbackHoanTacCaGhiNghiepVuVaKhoa() throws Exception {
        writes.failNextWrite();
        send(key, body(name)).andExpect(status().isNotFound());
        assertThat(categoryCount()).isEqualTo("0");
        send(key, body(name)).andExpect(status().isCreated());
        assertThat(categoryCount()).isEqualTo("1");
    }

    private ResultActions send(String idempotencyKey, String body) throws Exception {
        var request = post(PATH).header("Authorization", authorization).contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return mvc.perform(request);
    }

    private String body(String categoryName) {
        return """
                { "tag":"test", "name":%s }
                """.formatted(json.writeValueAsString(categoryName));
    }

    private String categoryCount() throws Exception {
        return ownerValue("SELECT count(*) FROM categories WHERE name LIKE '" + name + "%'");
    }

    private String keyCount() throws Exception {
        return ownerValue("SELECT count(*) FROM request_keys WHERE key = '" + UUID.fromString(key) + "'");
    }

    private long authorizeEmployeeWithPrivateRole() throws Exception {
        var ds = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        var fixtures = new Fixtures(ds, encoder, mvc, json);
        String roleCode = Fixtures.unique("role");
        fixtures.permission(fixtures.role(roleCode), "USER_MANAGE", false);
        String username = Fixtures.unique("user");
        long employee = fixtures.employee(username, username, PASSWORD, null, roleCode);
        authorization = token(username);
        return employee;
    }

    private void revoke(long employee) throws Exception {
        owner("DELETE FROM employee_roles WHERE employee_id = " + employee);
    }

    private void awaitClaimLock() {
        await().atMost(Duration.ofSeconds(4)).until(() -> "t".equals(ownerValue("""
                SELECT EXISTS (SELECT FROM pg_stat_activity
                    WHERE wait_event_type = 'Lock' AND query LIKE '%INSERT INTO request_keys%')
                """)));
    }

    @RestController
    static class TestController {

        private final IdempotencyService idempotency;
        private final TestWrites writes;

        TestController(IdempotencyService idempotency, TestWrites writes) {
            this.idempotency = idempotency;
            this.writes = writes;
        }

        @PostMapping(PATH)
        public ResponseEntity<?> write(IdempotencyRequest request, @RequestBody Map<String, String> body)
                throws Throwable {
            return idempotency.execute(request, writes::authorize, () -> writes.write(body.get("name")));
        }

        @PostMapping(PUBLIC_PATH)
        public ResponseEntity<?> publicWrite(IdempotencyRequest request, @RequestBody Map<String, String> body)
                throws Throwable {
            return idempotency.execute(request, () -> {}, () -> writes.write(Fixtures.unique(body.get("name"))));
        }
    }

    static class TestWrites {

        private final JdbcClient jdbc;
        private final PermissionReader permissions;
        private final AtomicInteger calls = new AtomicInteger();
        private final AtomicInteger nextStatus = new AtomicInteger(201);
        private volatile CountDownLatch entered = new CountDownLatch(0);
        private volatile CountDownLatch release = new CountDownLatch(0);
        private volatile boolean failNextWrite;

        TestWrites(JdbcClient jdbc, PermissionReader permissions) {
            this.jdbc = jdbc;
            this.permissions = permissions;
        }

        public void holdNextWrite() {
            calls.set(0);
            entered = new CountDownLatch(1);
            release = new CountDownLatch(1);
        }

        public boolean awaitWrite() throws InterruptedException {
            return entered.await(5, TimeUnit.SECONDS);
        }

        public void releaseWrite() {
            release.countDown();
        }

        public int callCount() {
            return calls.get();
        }

        public void failNextWrite() {
            failNextWrite = true;
        }

        public void returnNext(int status) {
            nextStatus.set(status);
        }

        public void authorize() {
            long employee = CurrentUser.employeeId().orElseThrow(() -> new AccessDeniedException("Cần nhân viên"));
            if (!permissions.permissions(employee).contains("USER_MANAGE")) {
                throw new AccessDeniedException("Cần quyền USER_MANAGE");
            }
        }

        public ResponseEntity<?> write(String name) throws InterruptedException {
            calls.incrementAndGet();
            int status = nextStatus.getAndSet(201);
            if (status == 409 || status == 423) {
                return ResponseEntity.status(status).body(Map.of("code", "TEST_ERROR"));
            }
            long id = jdbc.sql("INSERT INTO categories (name, is_active) VALUES (?, false) RETURNING id")
                    .param(name).query(Long.class).single();
            entered.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Hết thời gian chờ đề nghị song song");
            }
            if (failNextWrite) {
                failNextWrite = false;
                throw new NotFoundException("Không tìm thấy bản ghi kiểm thử");
            }
            if (status == 503) {
                return ResponseEntity.status(status).body(Map.of("code", "TEST_ERROR"));
            }
            if (status == 500) {
                // JSON biểu diễn được byte NUL, nhưng PostgreSQL JSONB không lưu được.
                return ResponseEntity.status(201).body(Map.of("invalid", "\0"));
            }
            return ResponseEntity.status(201).body(Map.of("id", id, "status", "CREATED"));
        }
    }
}

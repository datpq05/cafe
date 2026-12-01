package com.artisan.cafe;

import com.artisan.cafe.dto.request.LoginRequest;
import com.artisan.cafe.service.AuthService;
import com.artisan.cafe.service.impl.AuthServiceImpl;
import com.artisan.cafe.service.impl.LoginAttempts;
import com.artisan.cafe.support.Fixtures;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LoginLockoutTests extends IntegrationTestBase {

    @Autowired
    AuthService auth;
    @Autowired
    PlatformTransactionManager tx;
    @Autowired
    ApplicationContext context;
    @Autowired
    LoginAttempts attempts;

    private JdbcClient owner;
    private String username;
    private long employeeId;

    @BeforeEach
    void createAccount() {
        var dataSource = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        owner = JdbcClient.create(dataSource);
        username = Fixtures.unique("lockout");
        employeeId = new Fixtures(dataSource, encoder, mvc, json)
                .employee(Fixtures.unique("NV"), username, PASSWORD, null);
    }

    @Test
    void lanSaiThuNamKhoaNamPhutVaHetHanDangNhapLaiDuoc() throws Exception {
        for (int i = 1; i < 5; i++) {
            login("sai").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
            assertThat(failures()).isEqualTo(i);
        }
        OffsetDateTime before = databaseTime();
        login("sai").andExpect(status().isLocked()).andExpect(jsonPath("$.code").value("LOGIN_LOCKED"))
                .andExpect(jsonPath("$.message").isNotEmpty()).andExpect(jsonPath("$.fields").isEmpty());
        OffsetDateTime after = databaseTime();
        assertThat(failures()).isEqualTo(5);
        OffsetDateTime deadline = lockDeadline().orElseThrow();
        assertThat(deadline).isBetween(before.plusMinutes(5), after.plusMinutes(5));

        login(PASSWORD).andExpect(status().isLocked());
        assertThat(failures()).isEqualTo(5);
        assertThat(lockDeadline()).contains(deadline);

        expireLock();
        login(PASSWORD).andExpect(status().isOk());
        assertThat(failures()).isZero();
        assertThat(lockDeadline()).isEmpty();
        assertThat(owner.sql("SELECT last_failed_login_at IS NULL FROM employees WHERE id = ?")
                .param(employeeId).query(Boolean.class).single()).isTrue();
    }

    @Test
    void tenDangNhapKhongTonTaiCoCungPhanHoiKhoaNhuTaiKhoanThat() throws Exception {
        String unknown = Fixtures.unique("khong-ton-tai");
        for (int attempt = 1; attempt <= 6; attempt++) {
            int expected = attempt < 5 ? 401 : 423;
            var real = login("sai").andExpect(status().is(expected)).andReturn().getResponse();
            var missing = login(unknown, "sai").andExpect(status().is(expected)).andReturn().getResponse();
            assertThat(json.readTree(missing.getContentAsString())).isEqualTo(json.readTree(real.getContentAsString()));
        }
        assertThat(unknownFailures(usernameKey(unknown))).isEqualTo(5);
        login(Fixtures.unique("khong-ton-tai"), "sai").andExpect(status().isUnauthorized());
    }

    @Test
    void bienTheHoaThuongVaKhoangTrangCoCungPhanHoiChoCaHaiLoaiTen() throws Exception {
        String unknown = Fixtures.unique("khong-ton-tai");
        for (String format : List.of("%s", "%S", " %s ", "%s", "%s", "%s", "%s", "%S", " %s ")) {
            var real = login(String.format(Locale.ROOT, format, username), "sai").andReturn().getResponse();
            var missing = login(String.format(Locale.ROOT, format, unknown), "sai").andReturn().getResponse();
            assertThat(missing.getStatus()).as("Biến thể %s", format).isEqualTo(real.getStatus());
            assertThat(json.readTree(missing.getContentAsString())).isEqualTo(json.readTree(real.getContentAsString()));
        }
        assertThat(failures()).isEqualTo(5);
        assertThat(unknownFailures(usernameKey(unknown))).isEqualTo(5);
    }

    @Test
    void beanMoiVanDocDuocBoDemCuaCaHaiTuDatabase() throws Exception {
        String unknown = Fixtures.unique("khong-ton-tai");
        for (String name : List.of(username, unknown)) {
            for (int i = 0; i < 4; i++) {
                login(name, "sai").andExpect(status().isUnauthorized());
            }
        }

        try (var freshContext = new AnnotationConfigApplicationContext()) {
            freshContext.setParent(context);
            freshContext.register(RestartTransactions.class, AuthServiceImpl.class, LoginAttempts.class);
            freshContext.refresh();
            AuthService restarted = freshContext.getBean(AuthService.class);
            assertThat(restarted).isNotSameAs(auth);
            assertThat(freshContext.getBean(LoginAttempts.class)).isNotSameAs(attempts);
            for (String name : List.of(username, unknown)) {
                assertThatThrownBy(() -> restarted.login(wrongPassword(name))).isInstanceOf(LockedException.class);
            }
        }
    }

    @EnableTransactionManagement
    static class RestartTransactions {
    }

    @Test
    void sauHaiMuoiBonGioCaHaiDemLaiTuDau() throws Exception {
        String unknown = Fixtures.unique("khong-ton-tai");
        String key = usernameKey(unknown);
        owner.sql("""
                UPDATE employees SET failed_logins = 4, last_failed_login_at = clock_timestamp() - interval '25 hours'
                WHERE id = ?
                """).param(employeeId).update();
        owner.sql("""
                INSERT INTO unknown_login_attempts (username_key, failed_logins, last_failed_login_at)
                VALUES (?, 4, clock_timestamp() - interval '25 hours')
                """).param(key).update();

        login("sai").andExpect(status().isUnauthorized());
        login(unknown, "sai").andExpect(status().isUnauthorized());
        assertThat(failures()).isEqualTo(1);
        assertThat(unknownFailures(key)).isEqualTo(1);
    }

    @Test
    void jobChiXoaTenKhongTonTaiQuaHaiMuoiBonGioVaKhongBiKhoa() {
        String stale = usernameKey(Fixtures.unique("stale"));
        String locked = usernameKey(Fixtures.unique("locked"));
        String recent = usernameKey(Fixtures.unique("recent"));
        owner.sql("""
                INSERT INTO unknown_login_attempts (username_key, failed_logins, login_locked_until, last_failed_login_at) VALUES
                  (?, 5, clock_timestamp() - interval '1 minute', clock_timestamp() - interval '25 hours'),
                  (?, 5, clock_timestamp() + interval '5 minutes', clock_timestamp() - interval '25 hours'),
                  (?, 1, NULL, clock_timestamp())
                """).params(stale, locked, recent).update();

        attempts.purgeAbandonedUsernames();
        assertThat(owner.sql("SELECT username_key FROM unknown_login_attempts WHERE username_key IN (?, ?, ?)")
                .params(stale, locked, recent).query(String.class).list()).containsExactlyInAnyOrder(locked, recent);
    }

    @Test
    void lanSaiSauKhiHetKhoaBatDauDemLaiVaMatKhauDungXoaDem() throws Exception {
        owner.sql("""
                UPDATE employees SET failed_logins = 5, login_locked_until = now() - interval '1 second'
                WHERE id = ?
                """).param(employeeId).update();

        login("sai").andExpect(status().isUnauthorized());
        assertThat(failures()).isEqualTo(1);
        assertThat(lockDeadline()).isEmpty();
        login(PASSWORD).andExpect(status().isOk());
        assertThat(failures()).isZero();
    }

    @Test
    void cacLanSaiDongThoiChiDemDenNam() throws Exception {
        assertConcurrentAttempts(username);
        assertThat(failures()).isEqualTo(5);
        assertThat(lockDeadline()).isNotEmpty();
        login(PASSWORD).andExpect(status().isLocked());

        String unknown = Fixtures.unique("khong-ton-tai");
        assertConcurrentAttempts(unknown);
        assertThat(unknownFailures(usernameKey(unknown))).isEqualTo(5);
    }

    private void assertConcurrentAttempts(String name) throws Exception {
        int attempts = 8;
        CyclicBarrier start = new CyclicBarrier(attempts);
        try (var pool = Executors.newFixedThreadPool(attempts)) {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                results.add(pool.submit(() -> {
                    start.await(15, TimeUnit.SECONDS);
                    return login(name, "sai").andReturn().getResponse().getStatus();
                }));
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get(30, TimeUnit.SECONDS));
            }
            assertThat(statuses).containsExactlyInAnyOrder(401, 401, 401, 401, 423, 423, 423, 423);
        }
    }

    @Test
    void demLanSaiKhongBiHoanTacCungGiaoDichGoi() {
        var transaction = new TransactionTemplate(tx);
        String unknown = Fixtures.unique("khong-ton-tai");

        for (String name : List.of(username, unknown)) {
            assertThatThrownBy(() -> transaction.execute(state -> auth.login(wrongPassword(name))))
                    .isInstanceOf(BadCredentialsException.class);
        }
        assertThat(failures()).isEqualTo(1);
        assertThat(unknownFailures(usernameKey(unknown))).isEqualTo(1);
    }

    private LoginRequest wrongPassword(String name) {
        LoginRequest request = new LoginRequest();
        request.setUsername(name);
        request.setPassword("sai");
        return request;
    }

    private ResultActions login(String password) throws Exception {
        return login(username, password);
    }

    private ResultActions login(String loginName, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(loginName, password)));
    }

    private int failures() {
        return owner.sql("SELECT failed_logins FROM employees WHERE id = ?").param(employeeId)
                .query(Integer.class).single();
    }

    private int unknownFailures(String key) {
        return owner.sql("SELECT failed_logins FROM unknown_login_attempts WHERE username_key = ?").param(key)
                .query(Integer.class).single();
    }

    private String usernameKey(String name) {
        return owner.sql("SELECT encode(sha256(convert_to(?, 'UTF8')), 'hex')").param(name)
                .query(String.class).single();
    }

    private Optional<OffsetDateTime> lockDeadline() {
        return owner.sql("SELECT login_locked_until FROM employees WHERE id = ?").param(employeeId)
                .query(OffsetDateTime.class).optional();
    }

    private OffsetDateTime databaseTime() {
        return owner.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single();
    }

    private void expireLock() {
        owner.sql("UPDATE employees SET login_locked_until = now() - interval '1 second' WHERE id = ?")
                .param(employeeId).update();
    }
}

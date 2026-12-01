package com.artisan.cafe;

import com.artisan.cafe.auth.EmployeeRepository;
import com.artisan.cafe.common.config.AppProperties;
import com.artisan.cafe.common.config.WebSocketConfig;
import com.artisan.cafe.common.error.DbErrorTranslator;
import com.artisan.cafe.common.security.CustomerAuthentication;
import com.artisan.cafe.common.security.StaffAuthentication;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthAndPermissionTests extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;
    @Autowired
    PlatformTransactionManager tx;
    @Autowired
    DbErrorTranslator dbErrors;
    @Autowired
    WebSocketConfig webSocket;
    @Autowired
    EmployeeRepository employees;
    @Autowired
    AppProperties props;
    @Autowired
    JwtEncoder jwtEncoder;
    @Autowired
    JwtDecoder jwtDecoder;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private long id(String code) throws Exception {
        return Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = '" + code + "'"));
    }

    private void actAs(String code) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new StaffAuthentication(id(code), List.of()));
    }

    @Test
    void dangNhapDungTraPhienVaQuyen() throws Exception {
        String staffToken = token("quanly");
        assertThat(jwtDecoder.decode(staffToken.substring(7)).getClaims()).containsEntry("typ", "STAFF");
        mvc.perform(get("/api/auth/me").header("Authorization", staffToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("T2"))
                .andExpect(jsonPath("$.permissions[?(@ == 'PRODUCT_MANAGE')]").exists())
                .andExpect(jsonPath("$.permissions[?(@ == 'PAYROLL_VIEW')]").doesNotExist()) // cần PIN chủ quán
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void saiMatKhauVaKhongCoTaiKhoanCungMotLoi() throws Exception {
        for (String user : List.of("quanly", "khongco")) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginBody(user, "sai")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Tên đăng nhập hoặc mật khẩu không đúng"));
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.username").exists());
    }

    @Test
    void phienGiaBiTuChoi() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer abc.def.ghi")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", token("quanly") + "x")).andExpect(status().isUnauthorized());
    }

    @Test
    void phienKhongPhaiNhanVienBiTuChoiDuChuKyVaMaNhanVienDung() throws Exception {
        for (Object type : Arrays.asList(null, "CUSTOMER", "staff", 1)) {
            Instant now = Instant.now();
            var claims = JwtClaimsSet.builder().issuer(props.getJwt().getIssuer())
                    .subject(Long.toString(id("T2"))).issuedAt(now).expiresAt(now.plusSeconds(60));
            if (type != null) {
                claims.claim("typ", type);
            }
            String token = jwtEncoder.encode(JwtEncoderParameters.from(
                    JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
            String authorization = "Bearer " + token;
            for (String path : List.of("/api/auth/me", "/api/menu/categories")) {
                mvc.perform(get(path).header("Authorization", authorization))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
            }
            StompHeaderAccessor connect = StompHeaderAccessor.create(StompCommand.CONNECT);
            connect.setNativeHeader("Authorization", authorization);
            assertThatThrownBy(() -> webSocket.authorize(connect)).isInstanceOf(InvalidBearerTokenException.class);
            assertThat(connect.getUser()).isNull();
        }
    }

    @Test
    void khongQuyenKhongDoiDuocMon() throws Exception {
        mvc.perform(patch("/api/admin/products/{id}/status", ownerValue("SELECT id FROM products WHERE sku = 'B1'"))
                        .header("Authorization", token("phucvu")).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SOLD_OUT\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
        assertThat(ownerValue("SELECT status FROM products WHERE sku = 'B1'")).isEqualTo("ACTIVE");
    }

    @Test
    void quanLyDoiMonVaNhatKyGhiDungNguoi() throws Exception {
        String product = ownerValue("SELECT id FROM products WHERE sku = 'B1'");
        String token = token("quanly");
        for (String s : List.of("SOLD_OUT", "ACTIVE")) {
            mvc.perform(patch("/api/admin/products/{id}/status", product).header("Authorization", token)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + s + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(s));
        }
        assertThat(ownerValue("SELECT count(*) FROM audit_log WHERE module = 'products' AND action = 'UPDATE' AND record_id = '" + product
                + "' AND employee_id = " + id("T2") + " AND ip = '127.0.0.1'")).isEqualTo("2");
        mvc.perform(patch("/api/admin/products/{id}/status", product).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SAI\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void nghiViecMatPhienNgay() throws Exception {
        String token = token("sapnghi");
        owner("UPDATE employees SET status = 'TERMINATED', terminated_on = '2026-12-01' WHERE code = 'T4'");
        mvc.perform(get("/api/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginBody("sapnghi", PASSWORD))).andExpect(status().isUnauthorized());
    }

    @Test
    void luongChiThayCuaMinhVaKetNoiKhongGiuNguoiCu() throws Exception {
        TransactionTemplate t = new TransactionTemplate(tx);
        actAs("T3");
        assertThat(t.<Long>execute(s -> jdbc.sql("SELECT count(*) FROM payslips").query(Long.class).single())).isEqualTo(1);
        actAs("T1");
        assertThat(t.<Long>execute(s -> jdbc.sql("SELECT count(*) FROM payslips").query(Long.class).single())).isEqualTo(4);
        SecurityContextHolder.clearContext();
        assertThat(t.<Long>execute(s -> jdbc.sql("SELECT count(*) FROM payslips").query(Long.class).single())).isZero();
        for (int i = 0; i < 20; i++) { // ngoài transaction, trên mọi kết nối của pool
            assertThat(jdbc.sql("SELECT count(*) FROM payslips").query(Long.class).single()).isZero();
        }
    }

    @Test
    void giaoDichCuaKhachKhaiBaoDungNguoiVaKhongGiuLaiTrenKetNoi() throws Exception {
        long customerId = id("T2"); // Mã trùng nhân viên vẫn chỉ là danh tính khách.
        var transaction = new TransactionTemplate(tx);
        SecurityContextHolder.getContext().setAuthentication(new CustomerAuthentication(customerId));

        transaction.executeWithoutResult(state -> {
            assertThat(jdbc.sql("SELECT current_customer_id()").query(Long.class).single()).isEqualTo(customerId);
            assertThat(jdbc.sql("SELECT current_employee_id() IS NULL").query(Boolean.class).single()).isTrue();
        });
        assertThat(jdbc.sql("SELECT current_customer_id() IS NULL").query(Boolean.class).single()).isTrue();

        actAs("T2");
        transaction.executeWithoutResult(state -> {
            assertThat(jdbc.sql("SELECT current_employee_id()").query(Long.class).single()).isEqualTo(customerId);
            assertThat(jdbc.sql("SELECT current_customer_id() IS NULL").query(Boolean.class).single()).isTrue();
        });
    }

    @Test
    void khaiBaoHongKhongDeLaiTransactionDo() {
        TransactionTemplate t = new TransactionTemplate(tx);
        MockHttpServletRequest broken = new MockHttpServletRequest() {
            @Override
            public String getRemoteAddr() {
                throw new AssertionError("giả lập lỗi khi đang mở transaction");
            }
        };
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(broken));
        try {
            assertThatThrownBy(() -> t.execute(s -> 1)).isInstanceOf(AssertionError.class);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
        assertThat(TransactionSynchronizationManager.getResourceMap()).isEmpty();
        assertThat(t.<Integer>execute(s -> jdbc.sql("SELECT 1").query(Integer.class).single())).isEqualTo(1);
    }

    @Test
    void taiKhoanUngDungBiHanChe() {
        assertThat(jdbc.sql("SELECT current_user::text").query(String.class).single()).isEqualTo("cafe_be_app");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM orders").update()).rootCause().hasMessageContaining("permission denied");
        assertThatThrownBy(() -> jdbc.sql("SELECT * FROM flyway_schema_history").query(String.class).list()).rootCause().hasMessageContaining("permission denied");
        assertThatThrownBy(() -> jdbc.sql("CREATE TABLE x (id int)").update()).rootCause().hasMessageContaining("permission denied");
    }

    @Test
    void loiQuyTacDuocDoiMaKhongLoSql() {
        Throwable rule = catchThrowable(() -> jdbc.sql("INSERT INTO customers (full_name, points_balance) VALUES ('x', 5)").update());
        var res = dbErrors.translate(rule).orElseThrow();
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody().getCode()).isEqualTo("POINTS_DERIVED");
        assertThat(res.getBody().getMessage()).doesNotContain("INSERT").doesNotContain("PL/pgSQL");
        Throwable dup = catchThrowable(() -> jdbc.sql("INSERT INTO roles (code, name) VALUES ('OWNER', 'x')").update());
        assertThat(dbErrors.translate(dup).orElseThrow().getBody().getCode()).isEqualTo("DUPLICATE");
        assertThat(dbErrors.translate(new IllegalStateException("x"))).isEmpty();
    }

    @Test
    void kenhRealtimeNoiBoCanDangNhap() throws Exception {
        assertThatThrownBy(() -> webSocket.authorize(subscribe("/topic/staff/kitchen", null))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> webSocket.authorize(subscribe("/topic/**", null))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> webSocket.authorize(StompHeaderAccessor.create(StompCommand.SEND))).isInstanceOf(AccessDeniedException.class);
        webSocket.authorize(subscribe("/topic/public/queue", null));
        StompHeaderAccessor connect = StompHeaderAccessor.create(StompCommand.CONNECT);
        connect.setNativeHeader("Authorization", token("phucvu"));
        webSocket.authorize(connect);
        assertThat(connect.getUser().getName()).isEqualTo(String.valueOf(id("T3")));
        webSocket.authorize(subscribe("/topic/staff/kitchen", (StaffAuthentication) connect.getUser()));
        StompHeaderAccessor fake = StompHeaderAccessor.create(StompCommand.CONNECT);
        fake.setNativeHeader("Authorization", "Bearer sai");
        assertThatThrownBy(() -> webSocket.authorize(fake)).isInstanceOf(RuntimeException.class);
    }

    private StompHeaderAccessor subscribe(String to, StaffAuthentication user) {
        StompHeaderAccessor s = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        s.setDestination(to);
        s.setUser(user);
        return s;
    }
}

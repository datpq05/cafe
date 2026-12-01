package com.artisan.cafe;

import com.artisan.cafe.dto.request.LoginRequest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Flyway chạy bằng tài khoản sở hữu, ứng dụng chạy bằng tài khoản hạn chế như khi vận hành. */
@SpringBootTest
@AutoConfigureMockMvc
abstract class IntegrationTestBase {

    static final String PASSWORD = "mat-khau-thu-nghiem";
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16-alpine");
    private static boolean seeded;

    static {
        DB.start();
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    PasswordEncoder encoder;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", DB::getJdbcUrl);
        r.add("spring.datasource.username", () -> "cafe_be_app");
        r.add("spring.datasource.password", () -> "app-test");
        r.add("spring.flyway.user", DB::getUsername);
        r.add("spring.flyway.password", DB::getPassword);
        r.add("spring.flyway.placeholders.app_password", () -> "app-test");
        r.add("spring.flyway.placeholders.app_user", () -> "cafe_be_app");
        r.add("app.jwt.secret", () -> "khoa-chi-dung-cho-kiem-thu-0123456789");
    }

    @BeforeEach
    void seed() throws SQLException {
        if (seeded) {
            return;
        }
        String hash = encoder.encode(PASSWORD);
        owner("""
                INSERT INTO employees (code, full_name, position, employment_type, hired_on, username, password_hash) VALUES
                  ('T1', 'Chủ', 'Chủ quán', 'FULL_TIME', '2025-01-01', 'chu', '%1$s'),
                  ('T2', 'Quản lý', 'Quản lý', 'FULL_TIME', '2025-01-01', 'quanly', '%1$s'),
                  ('T3', 'Phục vụ', 'Phục vụ', 'PART_TIME', '2025-01-01', 'phucvu', '%1$s'),
                  ('T4', 'Sắp nghỉ', 'Quản lý', 'FULL_TIME', '2025-01-01', 'sapnghi', '%1$s')""".formatted(hash));
        owner("""
                INSERT INTO employee_roles SELECT e.id, r.id FROM employees e JOIN roles r ON r.code =
                  CASE e.code WHEN 'T1' THEN 'OWNER' WHEN 'T3' THEN 'SERVER' ELSE 'MANAGER' END""");
        owner("INSERT INTO categories (name, display_order) VALUES ('Cà phê', 1), ('Bánh', 2)");
        owner("""
                INSERT INTO products (category_id, sku, name, status) SELECT c.id, v.sku, v.n, v.s FROM (VALUES
                  ('Cà phê', 'A1', 'Artisan Latte', 'ACTIVE'), ('Cà phê', 'A2', 'Bạc xỉu', 'SOLD_OUT'),
                  ('Cà phê', 'A3', 'Món ngừng bán', 'INACTIVE'), ('Bánh', 'B1', 'Bánh 100% bơ', 'ACTIVE')) v(c, sku, n, s)
                JOIN categories c ON c.name = v.c""");
        owner("""
                INSERT INTO product_variants (product_id, name, price, is_active) SELECT p.id, v.n, v.p, v.a FROM products p
                CROSS JOIN (VALUES ('M', 55000, true), ('S', 49000, true), ('Cũ', 1000, false)) v(n, p, a)""");
        owner("INSERT INTO payroll_periods (period_month) VALUES ('2026-11-01')");
        owner("INSERT INTO payslips (period_id, employee_id, base_pay) SELECT p.id, e.id, 1000000 FROM payroll_periods p, employees e");
        seeded = true;
    }

    static void owner(String sql) throws SQLException {
        try (Connection c = DriverManager.getConnection(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
             Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    static String ownerValue(String sql) throws SQLException {
        try (Connection c = DriverManager.getConnection(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
             Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            return r.next() ? r.getString(1) : null;
        }
    }

    String loginBody(String username, String password) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);
        return json.writeValueAsString(request);
    }

    String token(String username) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginBody(username, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }
}

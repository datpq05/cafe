package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cơ sở dữ liệu riêng cho kiểm thử đơn: các dòng tạo ở đây không được làm lệch số liệu mẫu của MenuTests.
 * Dữ liệu nền dùng chung cả lớp; mỗi kiểm thử tự tạo bàn và đơn của mình.
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class OrderTestBase {

    static final String PASSWORD = "mat-khau-thu-nghiem";
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16-alpine");
    static final String ORDERS_TOPIC = "/topic/staff/orders";

    static {
        DB.start();
    }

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
        // application.yaml nạp ../.env của máy dev: cố định các giá trị có trong .env để test không phụ thuộc máy chạy
        // (không gọi Cloudinary thật, MoMo dùng loại giao dịch mặc định).
        r.add("app.media.cloudinary-url", () -> "");
        r.add("app.momo.request-type", () -> "captureWallet");
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    PasswordEncoder encoder;

    static DriverManagerDataSource ownerDs;
    static JdbcClient owner;
    static Fixtures fixtures;
    static long cashierId;
    static String cashier;
    static String barista;
    static long cashShift;
    static long latteM;
    static long latteS;
    static long softOutVariant;
    static long teaVariant;
    static long lowStockVariant;
    static long pearl;
    static long cheese;
    static long sugar70;
    static long sugar100;
    static long foreignOption;
    static String lowStockName;
    private static boolean seeded;

    @BeforeEach
    void seedCatalog() throws Exception {
        if (seeded) {
            return;
        }
        ownerDs = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        owner = JdbcClient.create(ownerDs);
        fixtures = new Fixtures(ownerDs, encoder, mvc, json);
        cashierId = fixtures.employee("CASH-1", "thungan", PASSWORD, null, "CASHIER");
        fixtures.employee("BAR-1", "phache", PASSWORD, null, "BARISTA");
        cashier = fixtures.token("thungan", PASSWORD);
        barista = fixtures.token("phache", PASSWORD);
        cashShift = fixtures.openCashShift(cashierId, "POS-ORDERS", 0);

        long category = fixtures.category("Thức uống");
        long latte = fixtures.product(category, "LATTE", "Artisan Latte");
        latteM = fixtures.variant(latte, "M", 55_000);
        latteS = fixtures.variant(latte, "S", 49_000);
        long toppings = fixtures.optionGroup("Topping", "TOPPING", 0, 2);
        fixtures.attachOptionGroup(latte, toppings);
        pearl = fixtures.optionValue(toppings, "Trân châu", 7_000);
        cheese = fixtures.optionValue(toppings, "Kem cheese", 10_000);
        long otherGroup = fixtures.optionGroup("Nhóm khác", "OTHER", 0, 1);
        foreignOption = fixtures.optionValue(otherGroup, "Không thuộc latte", 1_000);

        long tea = fixtures.product(category, "TEA", "Trà đào");
        teaVariant = fixtures.variant(tea, "L", 45_000);
        long sugar = fixtures.optionGroup("Đường", "SUGAR", 1, 1);
        fixtures.attachOptionGroup(tea, sugar);
        sugar70 = fixtures.optionValue(sugar, "70%", 0);
        sugar100 = fixtures.optionValue(sugar, "100%", 0);

        long soldOut = fixtures.product(category, "SOLDOUT", "Bạc xỉu");
        softOutVariant = fixtures.variant(soldOut, "M", 39_000);
        owner.sql("UPDATE products SET status = 'SOLD_OUT' WHERE id = ?").param(soldOut).update();

        lowStockName = "Sinh tố hết nguyên liệu";
        long lowStock = fixtures.product(category, "LOWSTOCK", lowStockName);
        lowStockVariant = fixtures.variant(lowStock, "M", 60_000);
        long ingredient = fixtures.ingredient("ORD-ING", "Xoài", "RAW", "g");
        fixtures.recipe(lowStockVariant, ingredient, new BigDecimal("200"), "ALL");
        seeded = true;
    }

    long newTable() {
        return fixtures.table(fixtures.area(Fixtures.unique("Khu")), Fixtures.unique("B"), 4);
    }

    static Map<String, Object> line(long variantId, int quantity, long... options) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("variantId", variantId);
        line.put("quantity", quantity);
        List<Long> ids = new ArrayList<>();
        for (long option : options) {
            ids.add(option);
        }
        line.put("optionValueIds", ids);
        return line;
    }

    @SafeVarargs
    static Map<String, Object> dineIn(long tableId, Map<String, Object>... lines) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("channel", "DINE_IN");
        body.put("tableId", tableId);
        body.put("items", List.of(lines));
        return body;
    }

    @SafeVarargs
    static Map<String, Object> takeaway(Map<String, Object>... lines) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("channel", "TAKEAWAY");
        body.put("items", List.of(lines));
        return body;
    }

    ResultActions send(String path, String token, Object body, UUID key) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            request = request.header("Authorization", token);
        }
        if (key != null) {
            request = request.header("Idempotency-Key", key.toString());
        }
        if (body != null) {
            request = request.content(json.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    ResultActions create(String token, Map<String, Object> body) throws Exception {
        return send("/api/pos/orders", token, body, UUID.randomUUID());
    }

    JsonNode created(Map<String, Object> body) throws Exception {
        return tree(create(cashier, body).andExpect(status().isCreated()));
    }

    long createdId(Map<String, Object> body) throws Exception {
        return created(body).get("id").asLong();
    }

    JsonNode tree(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    ResultActions action(long orderId, String action, String token) throws Exception {
        return send("/api/pos/orders/" + orderId + "/" + action, token, null, null);
    }

    void pay(long orderId) {
        long total = owner.sql("SELECT total FROM orders WHERE id = ?").param(orderId).query(Long.class).single();
        fixtures.pay(cashierId, orderId, "CASH", total, total, cashShift);
    }

    /** Đưa đơn qua các trạng thái bằng tài khoản sở hữu; chức năng pha chế thuộc tính năng khác. */
    void advance(long orderId, String... statuses) {
        for (String next : statuses) {
            owner.sql("UPDATE orders SET status = ? WHERE id = ?").param(next).param(orderId).update();
        }
    }

    String orderValue(long orderId, String column) {
        return owner.sql("SELECT " + column + "::text FROM orders WHERE id = ?").param(orderId)
                .query(String.class).optional().orElse(null);
    }

    long count(String sql, Object... params) {
        return owner.sql(sql).params(params).query(Long.class).single();
    }
}

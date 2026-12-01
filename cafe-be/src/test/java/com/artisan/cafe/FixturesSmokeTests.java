package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Separate database: fixture rows must not change MenuTests' shared seed counts. */
@SpringBootTest
@AutoConfigureMockMvc
class FixturesSmokeTests {

    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16-alpine");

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
    }

    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @Autowired PasswordEncoder encoder;

    @Test
    void fixturesSeedLoginStockRecipesAndPaymentThroughTriggers() throws Exception {
        var owner = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        var jdbc = new JdbcTemplate(owner);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(owner));
        var f = new Fixtures(owner, encoder, mvc, json);
        String password = UUID.randomUUID().toString();
        String pin = String.format("%06d", Math.floorMod(UUID.randomUUID().hashCode(), 1_000_000));
        String role = Fixtures.unique("ROLE");
        long roleId = f.role(role);
        for (String permission : new String[]{"ORDER_CREATE", "ORDER_PAYMENT", "CASH_SHIFT", "KITCHEN_UPDATE"}) {
            f.permission(roleId, permission, false);
        }
        f.permission(roleId, "ORDER_CANCEL", true);
        String username = Fixtures.unique("user");
        long employee = f.employee(Fixtures.unique("NV"), username, password, pin, role);
        assertThat(encoder.matches(pin, jdbc.queryForObject("SELECT pin_hash FROM employees WHERE id = ?", String.class, employee))).isTrue();
        mvc.perform(get("/api/auth/me").header("Authorization", f.token(username, password)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(employee))
                .andExpect(jsonPath("$.permissions[?(@ == 'ORDER_CANCEL')]").doesNotExist());

        long category = f.category(Fixtures.unique("Cà phê"));
        long product = f.product(category, Fixtures.unique("LATTE"), "Latte");
        long variant = f.variant(product, "M", 55_000L);
        long ingredient = f.ingredient(Fixtures.unique("NL"), Fixtures.unique("Sữa"), "RAW", "ml");
        long unit = f.purchaseUnit(ingredient, "lít", new BigDecimal("1000"));
        f.recipe(variant, ingredient, new BigDecimal("180"), "ALL");
        long group = f.optionGroup(Fixtures.unique("Topping"), "TOPPING", 0, 1);
        f.attachOptionGroup(product, group);
        long option = f.optionValue(group, "Thêm sữa", 7_000L);
        f.optionRecipe(option, ingredient, new BigDecimal("20"));
        f.optionScale(option, ingredient, 50);
        long supplier = f.supplier(Fixtures.unique("Nhà cung cấp"));
        long receipt = f.receiveStock(employee, supplier, ingredient, unit, new BigDecimal("2"), 30_000L);
        assertThat(jdbc.queryForObject("SELECT status FROM stock_documents WHERE id = ?", String.class, receipt)).isEqualTo("POSTED");
        assertThat(jdbc.queryForObject("SELECT on_hand FROM ingredients WHERE id = ?", BigDecimal.class, ingredient)).isEqualByComparingTo("2000");
        long table = f.table(f.area(Fixtures.unique("Tầng")), Fixtures.unique("Bàn"), 4);
        long order = tx.execute(s -> {
            jdbc.queryForObject("SELECT set_config('app.employee_id', ?, true)", String.class, Long.toString(employee));
            long id = jdbc.queryForObject("INSERT INTO orders (channel, table_id) VALUES ('DINE_IN', ?) RETURNING id", Long.class, table);
            long item = jdbc.queryForObject("INSERT INTO order_items (order_id, variant_id, quantity) VALUES (?, ?, 2) RETURNING id", Long.class, id, variant);
            jdbc.update("INSERT INTO order_item_options (order_item_id, option_value_id) VALUES (?, ?)", item, option);
            jdbc.update("UPDATE orders SET status = 'CONFIRMED' WHERE id = ?", id);
            jdbc.update("UPDATE orders SET status = 'PREPARING' WHERE id = ?", id);
            return id;
        });
        assertThat(jdbc.queryForObject("SELECT total FROM orders WHERE id = ?", Long.class, order)).isEqualTo(124_000L);
        assertThat(jdbc.queryForObject("SELECT on_hand FROM ingredients WHERE id = ?", BigDecimal.class, ingredient)).isEqualByComparingTo("1780");
        long shift = f.openCashShift(employee, Fixtures.unique("POS"), 500_000L);
        long payment = f.pay(employee, order, "CASH", 124_000L, 150_000L, shift);
        assertThat(jdbc.queryForObject("SELECT change_due FROM payments WHERE id = ?", Long.class, payment)).isEqualTo(26_000L);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM orders WHERE id = ?", String.class, order)).isEqualTo("PAID");
        assertThat(jdbc.queryForObject("SELECT expected_cash(?)", Long.class, shift)).isEqualTo(624_000L);
    }
}

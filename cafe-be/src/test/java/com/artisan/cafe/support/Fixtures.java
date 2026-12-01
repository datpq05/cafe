package com.artisan.cafe.support;

import com.artisan.cafe.dto.request.LoginRequest;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test-only seeding through the schema owner's DataSource, never the application DataSource.
 * Each write commits atomically so subsequent MockMvc requests can see it. Triggers remain enabled.
 * Money is integer VND; quantities and purchase-unit factors use BigDecimal.
 */
public final class Fixtures {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final PasswordEncoder encoder;
    private final MockMvc mvc;
    private final JsonMapper json;

    public Fixtures(DataSource ownerDataSource, PasswordEncoder encoder, MockMvc mvc, JsonMapper json) {
        this.jdbc = new JdbcTemplate(ownerDataSource);
        this.transactions = new TransactionTemplate(new DataSourceTransactionManager(ownerDataSource));
        this.encoder = encoder;
        this.mvc = mvc;
        this.json = json;
    }

    /** Unique natural keys let independent tests share a database without fixed IDs. */
    public static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    public long category(String name) {
        return write(() -> id("INSERT INTO categories (name) VALUES (?) RETURNING id", name));
    }

    public long product(long categoryId, String sku, String name) {
        return write(() -> id("INSERT INTO products (category_id, sku, name) VALUES (?, ?, ?) RETURNING id",
                categoryId, sku, name));
    }

    public long variant(long productId, String size, long price) {
        return write(() -> id("INSERT INTO product_variants (product_id, name, price) VALUES (?, ?, ?) RETURNING id",
                productId, size, price));
    }

    public long optionGroup(String name, String kind, int minSelect, int maxSelect) {
        return write(() -> id("""
                INSERT INTO option_groups (name, kind, min_select, max_select) VALUES (?, ?, ?, ?) RETURNING id
                """, name, kind, minSelect, maxSelect));
    }

    public void attachOptionGroup(long productId, long groupId) {
        write(() -> jdbc.update("INSERT INTO product_option_groups (product_id, group_id) VALUES (?, ?)", productId, groupId));
    }

    public long optionValue(long groupId, String name, long price) {
        return write(() -> id("INSERT INTO option_values (group_id, name, price) VALUES (?, ?, ?) RETURNING id",
                groupId, name, price));
    }

    public long ingredient(String code, String name, String kind, String unit) {
        return write(() -> id("INSERT INTO ingredients (code, name, kind, unit) VALUES (?, ?, ?, ?) RETURNING id",
                code, name, kind, unit));
    }

    public long purchaseUnit(long ingredientId, String name, BigDecimal factor) {
        return write(() -> id("INSERT INTO purchase_units (ingredient_id, name, factor) VALUES (?, ?, ?) RETURNING id",
                ingredientId, name, factor));
    }

    public long recipe(long variantId, long ingredientId, BigDecimal quantity, String appliesTo) {
        return write(() -> id("""
                INSERT INTO recipe_items (variant_id, ingredient_id, quantity, applies_to) VALUES (?, ?, ?, ?) RETURNING id
                """, variantId, ingredientId, quantity, appliesTo));
    }

    public void optionRecipe(long optionValueId, long ingredientId, BigDecimal quantity) {
        write(() -> jdbc.update("""
                INSERT INTO option_recipe_items (option_value_id, ingredient_id, quantity) VALUES (?, ?, ?)
                """, optionValueId, ingredientId, quantity));
    }

    public void optionScale(long optionValueId, long ingredientId, int percent) {
        write(() -> jdbc.update("INSERT INTO option_scales (option_value_id, ingredient_id, percent) VALUES (?, ?, ?)",
                optionValueId, ingredientId, percent));
    }

    public long supplier(String name) {
        return write(() -> id("INSERT INTO suppliers (name) VALUES (?) RETURNING id", name));
    }

    /** quantity/unitPrice refer to purchase units when provided, otherwise to the ingredient's stock unit. */
    public long receiveStock(long employeeId, long supplierId, long ingredientId, Long purchaseUnitId,
                             BigDecimal quantity, long unitPrice) {
        return write(() -> {
            actor(employeeId);
            long documentId = id("INSERT INTO stock_documents (kind, supplier_id, created_by) VALUES ('RECEIPT', ?, ?) RETURNING id",
                    supplierId, employeeId);
            jdbc.update("""
                    INSERT INTO stock_document_lines (document_id, ingredient_id, purchase_unit_id, quantity, unit_price)
                    VALUES (?, ?, ?, ?, ?)
                    """, documentId, ingredientId, purchaseUnitId, quantity, unitPrice);
            jdbc.update("UPDATE stock_documents SET status = 'POSTED' WHERE id = ?", documentId);
            return documentId;
        });
    }

    public long area(String name) {
        return write(() -> id("INSERT INTO areas (name) VALUES (?) RETURNING id", name));
    }

    public long table(long areaId, String code, int seats) {
        return write(() -> id("INSERT INTO cafe_tables (area_id, code, seats) VALUES (?, ?, ?) RETURNING id", areaId, code, seats));
    }

    /** Password and PIN are supplied by the test and only their hashes are persisted. */
    public long employee(String code, String username, String password, String pin, String... roleCodes) {
        return write(() -> {
            long employeeId = id("""
                    INSERT INTO employees (code, full_name, position, employment_type, hired_on, username, password_hash, pin_hash)
                    VALUES (?, ?, 'Test', 'FULL_TIME', business_date(), ?, ?, ?) RETURNING id
                    """, code, "Test " + code, username, encoder.encode(password), pin == null ? null : encoder.encode(pin));
            for (String roleCode : roleCodes) {
                long roleId = jdbc.queryForObject("SELECT id FROM roles WHERE code = ?", Long.class, roleCode);
                jdbc.update("INSERT INTO employee_roles (employee_id, role_id) VALUES (?, ?)", employeeId, roleId);
            }
            return employeeId;
        });
    }

    /** Use a private role to test exact permissions without modifying seeded application roles. */
    public long role(String code) {
        return write(() -> id("INSERT INTO roles (code, name) VALUES (?, ?) RETURNING id", code, code));
    }

    public void permission(long roleId, String permissionCode, boolean requiresPin) {
        write(() -> jdbc.update("INSERT INTO role_permissions (role_id, permission_code, requires_pin) VALUES (?, ?, ?)",
                roleId, permissionCode, requiresPin));
    }

    /** Returns the complete Authorization header, including the Bearer prefix. */
    public String token(String username, String password) throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(request)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }

    public long openCashShift(long employeeId, String register, long openingCash) {
        return write(() -> {
            actor(employeeId);
            return id("INSERT INTO cash_shifts (opened_by, register, opening_cash) VALUES (?, ?, ?) RETURNING id",
                    employeeId, register, openingCash);
        });
    }

    /** Inserts a successful non-gateway payment; the database derives paid_at and order payment_status. */
    public long pay(long employeeId, long orderId, String method, long amount, Long tendered, Long cashShiftId) {
        return write(() -> {
            actor(employeeId);
            return id("""
                    INSERT INTO payments (order_id, method, amount, tendered, cash_shift_id, received_by, status)
                    VALUES (?, ?, ?, ?, ?, ?, 'PAID') RETURNING id
                    """, orderId, method, amount, tendered, cashShiftId, employeeId);
        });
    }

    public long cashOut(long employeeId, long shiftId, long amount, String note) {
        return write(() -> {
            actor(employeeId);
            long catId = id("SELECT id FROM expense_categories WHERE code = 'OTHER'");
            return id("""
                    INSERT INTO cash_transactions (fund, direction, category_id, amount, cash_shift_id, note, created_by)
                    VALUES ('CASH', 'OUT', ?, ?, ?, ?, ?) RETURNING id
                    """, catId, amount, shiftId, note, employeeId);
        });
    }

    public long refundCash(long employeeId, long approverId, long paymentId, long shiftId, long amount, String reason) {
        return write(() -> {
            actor(employeeId);
            return id("""
                    INSERT INTO payment_refunds (payment_id, method, amount, reason, cash_shift_id, approved_by, created_by)
                    VALUES (?, 'CASH', ?, ?, ?, ?, ?) RETURNING id
                    """, paymentId, amount, reason, shiftId, approverId, employeeId);
        });
    }

    private void actor(long employeeId) {
        jdbc.queryForObject("SELECT set_config('app.employee_id', ?, true)", String.class, Long.toString(employeeId));
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private <T> T write(Supplier<T> action) {
        return transactions.execute(status -> action.get());
    }
}

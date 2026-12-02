package com.artisan.cafe;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderQuoteTests extends OrderTestBase {

    @Test
    void doiChuThuHoiLienKetVaDoiDiemCanDungJwt() throws Exception {
        String phoneA = "09" + String.format("%08d", java.util.concurrent.ThreadLocalRandom.current().nextInt(100_000_000));
        String phoneB = "08" + phoneA.substring(2);
        long a = owner.sql("INSERT INTO customers(full_name,phone,password_hash) VALUES ('A',?,?) RETURNING id")
                .params(phoneA, encoder.encode(PASSWORD)).query(Long.class).single();
        long b = owner.sql("INSERT INTO customers(full_name,phone,password_hash) VALUES ('B',?,?) RETURNING id")
                .params(phoneB, encoder.encode(PASSWORD)).query(Long.class).single();
        owner.sql("INSERT INTO points_ledger(customer_id,created_by,kind,points,reason) VALUES (?,?,'ADJUST',100,'test')")
                .params(b, cashierId).update();
        var body = takeaway(line(latteM, 1));
        body.put("customerId", a);
        long order = createdId(body);
        String oldToken = orderValue(order, "guest_token");
        mvc.perform(put("/api/pos/orders/" + order + "/customer").header("Authorization", cashier)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"customerId\":" + b + "}"))
                .andExpect(status().isOk());
        String currentToken = orderValue(order, "guest_token");
        assertThat(currentToken).isNotEqualTo(oldToken);
        mvc.perform(get("/api/public/orders/" + oldToken)).andExpect(status().isNotFound());
        mvc.perform(put("/api/pos/orders/" + order + "/customer").header("Authorization", cashier)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"customerId\":null}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/public/orders/" + currentToken)).andExpect(status().isNotFound());
        String unlinkedToken = orderValue(order, "guest_token");
        assertThat(unlinkedToken).isNotEqualTo(currentToken);
        mvc.perform(put("/api/pos/orders/" + order + "/customer").header("Authorization", cashier)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"customerId\":" + b + "}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/public/orders/" + unlinkedToken)).andExpect(status().isNotFound());
        currentToken = orderValue(order, "guest_token");
        send("/api/public/orders/" + currentToken + "/points", null, Map.of("points", 1), null)
                .andExpect(status().isForbidden());
        String tokenA = "Bearer " + tree(send("/api/customer/auth/login", null,
                Map.of("phone", phoneA, "password", PASSWORD), null).andExpect(status().isOk()))
                .path("accessToken").asString();
        send("/api/public/orders/" + currentToken + "/points", tokenA, Map.of("points", 1), null)
                .andExpect(status().isForbidden());
        assertThat(count("SELECT points_balance FROM customers WHERE id = ?", b)).isEqualTo(100);
        String tokenB = "Bearer " + tree(send("/api/customer/auth/login", null,
                Map.of("phone", phoneB, "password", PASSWORD), null).andExpect(status().isOk()))
                .path("accessToken").asString();
        send("/api/public/orders/" + currentToken + "/points", tokenB, Map.of("points", 1.9), null)
                .andExpect(status().isBadRequest());
        send("/api/public/orders/" + currentToken + "/points", tokenB, Map.of("points", 1), null)
                .andExpect(status().isOk());
        assertThat(count("SELECT points_balance FROM customers WHERE id = ?", b)).isEqualTo(99);
    }

    @Test
    void diemVaTienPhaiLaSoNguyenJson() throws Exception {
        var body = takeaway(line(latteM, 1));
        body.put("points", 1.9);
        send("/api/public/quote", null, body, null).andExpect(status().isBadRequest());
        createPublic(null, body).andExpect(status().isBadRequest());
        create(cashier, body).andExpect(status().isBadRequest());
        body.remove("points");
        body.put("expectedTotal", 150000.9);
        createPublic(null, body).andExpect(status().isBadRequest());
    }

    @Test
    void optionPricesAndPercentRoundingMatchRealOrdersWithoutReservingPromo() throws Exception {
        String code = "QUOTE-" + UUID.randomUUID();
        owner.sql("""
                INSERT INTO promotions (name, code, kind, value, starts_at, ends_at, usage_limit)
                VALUES (:code, :code, 'PERCENT', 15, now() - interval '1 day', now() + interval '1 day', 2)
                """).param("code", code).update();
        long product = fixtures.product(count("SELECT category_id FROM products LIMIT 1"), code, "Latte báo giá");
        fixtures.attachOptionGroup(product, count("SELECT group_id FROM option_values WHERE id = ?", pearl));
        long variant = fixtures.variant(product, "M", 55_003);
        var body = takeaway(line(variant, 2, pearl, cheese));
        body.put("promotionCode", code);
        long previousOrders = count("SELECT count(*) FROM orders");
        long previousAudit = count("SELECT count(*) FROM audit_log");

        var quote = tree(send("/api/public/quote", null, body, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].unitPrice").value(72_003))
                .andExpect(jsonPath("$.subtotal").value(144_006))
                // 15% của 144006 là 21600,9; bỏ phần lẻ đồng.
                .andExpect(jsonPath("$.promotionDiscount").value(21_600))
                .andExpect(jsonPath("$.total").value(122_406)));
        assertThat(count("SELECT count(*) FROM orders")).isEqualTo(previousOrders);
        assertThat(count("SELECT count(*) FROM audit_log")).isEqualTo(previousAudit);
        assertThat(count("SELECT used_count FROM promotions WHERE code = ?", code)).isZero();

        body.put("expectedTotal", quote.path("total").asLong());
        createPublic(null, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(122_406));
        create(cashier, body).andExpect(status().isCreated()).andExpect(jsonPath("$.total").value(122_406));
        send("/api/public/quote", null, body, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROMO_USED_UP"));
    }

    @Test
    void rulePromotionAndPointsMatchCheckoutWithoutSpendingPointsInQuote() throws Exception {
        long customer = owner.sql("""
                INSERT INTO customers (full_name, phone, password_hash) VALUES ('Khách báo giá', '0900170050', :hash)
                RETURNING id
                """).param("hash", encoder.encode(PASSWORD)).query(Long.class).single();
        owner.sql("""
                INSERT INTO points_ledger (customer_id, created_by, kind, points, reason)
                VALUES (?, ?, 'ADJUST', 620, 'Điểm kiểm thử')
                """).params(customer, cashierId).update();
        var login = tree(send("/api/customer/auth/login", null,
                Map.of("phone", "0900170050", "password", PASSWORD), null).andExpect(status().isOk()));
        String token = "Bearer " + login.path("accessToken").asString();
        String code = "TOPPING-QUOTE";
        owner.sql("""
                INSERT INTO promotions (name, code, kind, rule, starts_at, ends_at)
                VALUES (:code, :code, 'FREE_TOPPING', '{"maxQty":1}', now() - interval '1 day', now() + interval '1 day')
                """).param("code", code).update();
        var body = takeaway(line(latteM, 1, pearl, cheese));
        body.put("promotionCode", code);
        body.put("points", 620);
        send("/api/public/quote", null, body, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROMO_TIER"));
        body.put("points", Long.MAX_VALUE);
        send("/api/public/quote", token, body, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        body.put("points", 620);
        send("/api/public/quote", token, body, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(72_000))
                .andExpect(jsonPath("$.promotionDiscount").value(10_000))
                .andExpect(jsonPath("$.pointsDiscount").value(62_000))
                .andExpect(jsonPath("$.total").value(0));
        assertThat(count("SELECT points_balance FROM customers WHERE id = ?", customer)).isEqualTo(620);
        assertThat(count("SELECT count(*) FROM points_ledger WHERE customer_id = ?", customer)).isEqualTo(1);
        assertThat(count("SELECT used_count FROM promotions WHERE code = ?", code)).isZero();

        body.put("expectedTotal", 0);
        createPublic(token, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(0));
        assertThat(count("SELECT points_balance FROM customers WHERE id = ?", customer)).isZero();
        send("/api/public/quote", token, body, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("POINTS_INSUFFICIENT"));
    }

    @Test
    void invalidOptionsAreRejectedInQuoteAndBothCreateEndpoints() throws Exception {
        for (var item : List.of(line(teaVariant, 1), line(teaVariant, 1, sugar70, sugar100),
                line(latteM, 1, sugar70), line(latteM, 1, pearl, pearl))) {
            var body = takeaway(item);
            send("/api/public/quote", null, body, null).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
            createPublic(null, body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
            create(cashier, body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
    }

    @Test
    void menuListsRequiredGroupsAndMarksUnavailableValues() throws Exception {
        long product = fixtures.product(count("SELECT category_id FROM products LIMIT 1"), "QUOTE-TEA", "Trà báo giá");
        long variant = fixtures.variant(product, "M", 45_000);
        long group = fixtures.optionGroup("Đường cho trà báo giá", "SUGAR", 1, 1);
        fixtures.attachOptionGroup(product, group);
        long unavailable = fixtures.optionValue(group, "Tạm hết", 1_000);
        owner.sql("UPDATE option_values SET is_available = false WHERE id = ?").param(unavailable).update();

        mvc.perform(get("/api/menu/products/" + product)).andExpect(status().isOk())
                .andExpect(jsonPath("$.optionGroups[0].required").value(true))
                .andExpect(jsonPath("$.optionGroups[0].maxSelect").value(1))
                .andExpect(jsonPath("$.optionGroups[0].values[0].id").value(unavailable))
                .andExpect(jsonPath("$.optionGroups[0].values[0].price").value(1_000))
                .andExpect(jsonPath("$.optionGroups[0].values[0].available").value(false));
        mvc.perform(get("/api/menu/products").param("q", "Trà báo giá")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].optionGroups[0].id").value(group));
        send("/api/public/quote", null, takeaway(line(variant, 1, unavailable)), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OPTION_UNAVAILABLE"));
    }

    @Test
    void quoteChecksSaleWindowAndKeepsPosStockPolicy() throws Exception {
        long category = count("SELECT category_id FROM products LIMIT 1");
        long product = fixtures.product(category, "QUOTE-WINDOW", "Món có khung giờ");
        long variant = fixtures.variant(product, "M", 40_000);
        owner.sql("UPDATE products SET available_from = '23:59:59', available_to = '23:59:59' WHERE id = ?")
                .param(product).update();
        send("/api/public/quote", null, takeaway(line(variant, 1)), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_OUTSIDE_SALE_WINDOW"));
        send("/api/public/quote", null, takeaway(line(softOutVariant, 1)), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_UNAVAILABLE"));
        var body = takeaway(line(lowStockVariant, 1));
        send("/api/public/quote", null, body, null).andExpect(status().isConflict());
        body.put("pos", true);
        send("/api/public/quote", null, body, null).andExpect(status().isForbidden());
        send("/api/public/quote", cashier, body, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings[0]").value(lowStockName));
    }

    private ResultActions createPublic(String token, Map<String, Object> body) throws Exception {
        Map<String, Object> payload = new java.util.LinkedHashMap<>(body);
        if (token == null) {
            payload.putIfAbsent("guestPhone", "0900000003");
        }
        var request = post("/api/public/orders").contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .content(json.writeValueAsString(payload))
                .with(r -> {
                    r.setRemoteAddr("192.0.2.55");
                    return r;
                });
        if (token != null) {
            request.header("Authorization", token);
        }
        return mvc.perform(request);
    }
}

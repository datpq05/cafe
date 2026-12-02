package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CanvasSalesTests extends OrderTestBase {

    @Test
    void adminLuuKhungGioMenuVaDonCungApDung() throws Exception {
        String username = Fixtures.unique("sale");
        long managerId = fixtures.employee(Fixtures.unique("M"), username, PASSWORD, null, "MANAGER");
        String manager = fixtures.token(username, PASSWORD);
        long category = fixtures.category(Fixtures.unique("Sale"));
        long product = fixtures.product(category, Fixtures.unique("TIME"), "Trà theo giờ");
        long variant = fixtures.variant(product, "M", 20_000);
        String productPath = "/api/admin/products/" + product;
        String menuPath = "/api/menu/products/" + product;

        var body = new LinkedHashMap<String, Object>(Map.of(
                "categoryId", category, "sku", Fixtures.unique("SALE"), "name", "Trà theo giờ",
                "station", "BAR", "variants", List.of(Map.of("id", variant, "name", "M", "price", 20_000))));
        var original = tree(mvc.perform(get(productPath).header("Authorization", manager)).andExpect(status().isOk()));
        body.put("updatedAt", original.get("updatedAt").asString());
        // Giờ từ đầu ngày đến 1 microsecond trước ngày kế tiếp: bao phủ mọi giờ có thể đọc từ DB.
        body.put("availableFrom", "00:00:00");
        body.put("availableTo", "23:59:59.999999");
        var open = tree(updateProduct(productPath, manager, body).andExpect(status().isOk()));
        assertThat(open.get("availableTo").asString()).isEqualTo("23:59:59.999999");
        mvc.perform(get(menuPath)).andExpect(jsonPath("$.availableForSale").value(true));
        create(cashier, takeaway(line(variant, 1))).andExpect(status().isCreated());
        var publicOrder = takeaway(line(variant, 1));
        publicOrder.put("guestPhone", "0900000001");
        send("/api/public/orders", null, publicOrder, UUID.randomUUID())
                .andExpect(status().isCreated());

        // Dùng khung một thời điểm cách giờ hiện tại hai giờ để test không phụ thuộc giờ chạy.
        String closed = owner.sql("SELECT ((now() AT TIME ZONE 'Asia/Ho_Chi_Minh') + interval '2 hours')::time::text")
                .query(String.class).single();
        body.put("updatedAt", open.get("updatedAt").asString());
        body.put("availableFrom", "12:00:00");
        body.put("availableTo", "08:00:00");
        updateProduct(productPath, manager, body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        body.put("availableFrom", closed);
        body.put("availableTo", closed);
        var saved = tree(updateProduct(productPath, manager, body).andExpect(status().isOk()));
        assertThat(LocalTime.parse(saved.get("availableFrom").asString())).isEqualTo(LocalTime.parse(closed));
        mvc.perform(get(menuPath)).andExpect(jsonPath("$.availableForSale").value(false));
        mvc.perform(get("/api/menu/products").param("categoryId", Long.toString(category)))
                .andExpect(jsonPath("$.items[0].availableForSale").value(false));
        create(cashier, takeaway(line(variant, 1))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_OUTSIDE_SALE_WINDOW"));
        send("/api/public/orders", null, publicOrder, UUID.randomUUID())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCT_OUTSIDE_SALE_WINDOW"));
        assertThat(count("SELECT count(*) FROM order_items WHERE variant_id = ?", variant)).isEqualTo(2);

        assertThat(count("""
                SELECT count(*) FROM audit_log WHERE employee_id = ? AND module = 'products' AND record_id = ?
                  AND old_value->>'available_from' = '00:00:00' AND new_value->>'available_from' = ?
                """, managerId, Long.toString(product), closed)).isEqualTo(1);
    }

    private ResultActions updateProduct(String path, String token, Map<String, Object> body) throws Exception {
        return mvc.perform(put(path).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    @Test
    void bienKhungGioTinhCaHaiDauVaChapNhanDuLieuCuThieuMotDau() {
        assertThat(owner.sql("""
                SELECT product_sale_window_open(time '08:00', time '12:00', time '08:00')
                   AND product_sale_window_open(time '08:00', time '12:00', time '12:00')
                   AND NOT product_sale_window_open(time '08:00', time '12:00', time '12:00:00.000001')
                   AND NOT product_sale_window_open(time '08:00', NULL, time '07:59:59.999999')
                   AND product_sale_window_open(NULL, NULL, time '00:00')
                """).query(Boolean.class).single()).isTrue();
    }

    @Test
    void hangChoChiThemTenMonChoSoDangMoi() throws Exception {
        var request = takeaway(line(latteM, 1), line(latteS, 1));
        request.put("guestName", "Tên khách kiểm thử");
        request.put("guestPhone", "0900000001");
        var order = tree(send("/api/public/orders", null, request, UUID.randomUUID()).andExpect(status().isCreated()));
        long orderId = owner.sql("SELECT id FROM orders WHERE code = ?").param(order.get("code").asString())
                .query(Long.class).single();
        int number = order.get("queueNumber").asInt();
        pay(orderId);
        advance(orderId, "CONFIRMED", "PREPARING", "READY");

        var response = tree(mvc.perform(get("/api/public/queue")).andExpect(status().isOk())
                .andExpect(jsonPath("$.serving[?(@ == %d)]", number).isNotEmpty())
                .andExpect(jsonPath("$.preparing").isArray()));
        var found = response.get("servingDetails").valueStream()
                .filter(row -> row.get("queueNumber").asInt() == number).findFirst().orElseThrow();
        assertThat(found.get("itemNames").valueStream().map(node -> node.asString()).toList())
                .containsExactly("Artisan Latte");
        assertThat(response.toString()).doesNotContain("Tên khách kiểm thử", "0900000001");
    }
}

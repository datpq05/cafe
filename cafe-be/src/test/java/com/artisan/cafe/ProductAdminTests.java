package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProductAdminTests extends OrderTestBase {

    private String managerToken;

    @BeforeAll
    void initManager() throws Exception {
        seedCatalog();
        fixtures.employee(Fixtures.unique("MGR"), "quanly_menu", PASSWORD, null, "MANAGER");
        managerToken = fixtures.token("quanly_menu", PASSWORD);
    }

    @Test
    void thuNganKhongCoQuyenProductManageBiChan403() throws Exception {
        mvc.perform(get("/api/admin/products").header("Authorization", cashier))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/categories").header("Authorization", cashier)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Test\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void taoMonBaSizeKemTuyChonVaDatDuocTuPos() throws Exception {
        // Tạo nhóm tùy chọn và giá trị tùy chọn qua API
        JsonNode group = tree(mvc.perform(post("/api/admin/option-groups")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", Fixtures.unique("Đá"),
                                "kind", "ICE",
                                "minSelect", 0,
                                "maxSelect", 1))))
                .andExpect(status().isCreated()));
        long groupId = group.get("id").asLong();

        long iceValId = tree(mvc.perform(post("/api/admin/option-values")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "groupId", groupId,
                                "name", "Ít đá",
                                "price", 2_000,
                                "isDefault", true,
                                "available", true,
                                "displayOrder", 1))))
                .andExpect(status().isCreated())).get("id").asLong();

        // Tạo danh mục
        long catId = tree(mvc.perform(post("/api/admin/categories")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", Fixtures.unique("Trà đặc biệt"), "displayOrder", 5))))
                .andExpect(status().isCreated())).get("id").asLong();

        // Tạo món 3 size + nhóm tùy chọn trong 1 request
        String sku = Fixtures.unique("SKU");
        String name = Fixtures.unique("Trà Sen Vàng");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("categoryId", catId);
        body.put("sku", sku);
        body.put("name", name);
        body.put("station", "BAR");
        body.put("status", "ACTIVE");
        body.put("optionGroupIds", List.of(groupId));
        body.put("variants", List.of(
                Map.of("name", "S", "price", 39_000, "active", true),
                Map.of("name", "M", "price", 45_000, "active", true),
                Map.of("name", "L", "price", 52_000, "active", true)));

        JsonNode created = tree(mvc.perform(post("/api/admin/products")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variants.length()").value(3))
                .andExpect(jsonPath("$.optionGroupIds[0]").value(groupId)));
        long variantMId = created.get("variants").get(1).get("id").asLong();

        // Hiện trên thực đơn công khai
        mvc.perform(get("/api/menu/products").param("q", name))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].sku").value(sku))
                .andExpect(jsonPath("$.items[0].variants.length()").value(3));

        // Đặt được từ POS
        send("/api/pos/orders", cashier, takeaway(line(variantMId, 1, iceValId)), UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(47_000));
    }

    @Test
    void xoaMonDaCoDonBiChanVaNgungBanThiDuocVaChongActiveKhongCoSize() throws Exception {
        // Món đã có đơn -> DELETE trả 409 PRODUCT_HAS_ORDERS
        long catId = fixtures.category(Fixtures.unique("DelCat"));
        long prodId = fixtures.product(catId, Fixtures.unique("DEL"), "Món có đơn");
        long varId = fixtures.variant(prodId, "M", 40_000);
        createdId(takeaway(line(varId, 1)));

        mvc.perform(delete("/api/admin/products/" + prodId).header("Authorization", managerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_HAS_ORDERS"));

        // Chuyển sang INACTIVE thì được
        mvc.perform(patch("/api/admin/products/" + prodId + "/status")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        // Món chưa có variant active -> không thể chuyển ACTIVE (FR-004)
        long emptyProd = tree(mvc.perform(post("/api/admin/products")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "sku", Fixtures.unique("NOACT"),
                                "name", "Món chưa mở size",
                                "status", "INACTIVE",
                                "variants", List.of(Map.of("name", "M", "price", 30_000, "active", false))))))
                .andExpect(status().isCreated())).get("id").asLong();

        mvc.perform(patch("/api/admin/products/" + emptyProd + "/status")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_NO_ACTIVE_VARIANT"));

        // Xóa món chưa từng có đơn -> thành công 204
        mvc.perform(delete("/api/admin/products/" + emptyProd).header("Authorization", managerToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void doiGiaGiuNguyenDonCuGhiAuditLogVaChongGhiDeStaleData() throws Exception {
        long catId = fixtures.category(Fixtures.unique("AuditCat"));
        JsonNode prod = tree(mvc.perform(post("/api/admin/products")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "sku", Fixtures.unique("PRC"),
                                "name", "Trà ô long",
                                "variants", List.of(Map.of("name", "M", "price", 40_000, "active", true))))))
                .andExpect(status().isCreated()));
        long prodId = prod.get("id").asLong();
        long varId = prod.get("variants").get(0).get("id").asLong();
        String staleUpdatedAt = prod.get("updatedAt").asString();

        // Tạo đơn với giá cũ 40.000đ
        long orderId = createdId(takeaway(line(varId, 1)));

        // Người 1 cập nhật giá lên 48.000đ với updatedAt hợp lệ
        Map<String, Object> update1 = new LinkedHashMap<>();
        update1.put("categoryId", catId);
        update1.put("sku", prod.get("sku").asString());
        update1.put("name", "Trà ô long");
        update1.put("status", "ACTIVE");
        update1.put("updatedAt", staleUpdatedAt);
        update1.put("variants", List.of(Map.of("id", varId, "name", "M", "price", 48_000, "active", true)));
        mvc.perform(put("/api/admin/products/" + prodId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants[0].price").value(48_000));

        // Đơn cũ vẫn giữ giá 40.000đ và audit_log có giá trước/sau
        assertThat(orderValue(orderId, "total")).isEqualTo("40000");
        assertThat(count("""
                SELECT count(*) FROM audit_log
                WHERE module = 'product_variants' AND record_id = ? AND action = 'UPDATE'
                  AND old_value ->> 'price' = '40000' AND new_value ->> 'price' = '48000'
                """, String.valueOf(varId))).isEqualTo(1);

        // Người 2 gửi bản cũ (staleUpdatedAt) -> 409 STALE_DATA
        mvc.perform(put("/api/admin/products/" + prodId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DATA"));
    }

    @Test
    void nhanBanMonVaSapXepThuTuDanhMuc() throws Exception {
        long cat1 = tree(mvc.perform(post("/api/admin/categories")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", Fixtures.unique("SortA"), "displayOrder", 10))))
                .andExpect(status().isCreated())).get("id").asLong();
        long cat2 = tree(mvc.perform(post("/api/admin/categories")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", Fixtures.unique("SortB"), "displayOrder", 20))))
                .andExpect(status().isCreated())).get("id").asLong();

        // Đảo thứ tự cat2 lên trước cat1
        mvc.perform(put("/api/admin/categories/order")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("categoryIds", List.of(cat2, cat1)))))
                .andExpect(status().isOk());

        JsonNode menuCats = tree(mvc.perform(get("/api/menu/categories")).andExpect(status().isOk()));
        int idx1 = -1;
        int idx2 = -1;
        for (int i = 0; i < menuCats.size(); i++) {
            long id = menuCats.get(i).get("id").asLong();
            if (id == cat1) idx1 = i;
            if (id == cat2) idx2 = i;
        }
        assertThat(idx2).isGreaterThanOrEqualTo(0);
        assertThat(idx1).isGreaterThan(idx2);

        // Tạo món kèm công thức rồi nhân bản -> mã mới, INACTIVE, giữ size, tùy chọn, công thức
        long groupId = fixtures.optionGroup(Fixtures.unique("OptDup"), "TOPPING", 0, 1);
        JsonNode src = tree(mvc.perform(post("/api/admin/products")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "categoryId", cat1,
                                "sku", Fixtures.unique("SRC"),
                                "name", "Món gốc",
                                "optionGroupIds", List.of(groupId),
                                "variants", List.of(Map.of("name", "M", "price", 50_000, "active", true))))))
                .andExpect(status().isCreated()));
        long srcId = src.get("id").asLong();
        long srcVarId = src.get("variants").get(0).get("id").asLong();
        long ingId = fixtures.ingredient(Fixtures.unique("ING"), Fixtures.unique("Đường"), "RAW", "g");
        fixtures.recipe(srcVarId, ingId, new BigDecimal("15.000"), "ALL");

        JsonNode dup = tree(mvc.perform(post("/api/admin/products/" + srcId + "/duplicate")
                        .header("Authorization", managerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.variants.length()").value(1))
                .andExpect(jsonPath("$.optionGroupIds[0]").value(groupId)));
        assertThat(dup.get("sku").asString()).isNotEqualTo(src.get("sku").asString());
        long dupVarId = dup.get("variants").get(0).get("id").asLong();
        assertThat(count("SELECT count(*) FROM recipe_items WHERE variant_id = ?", dupVarId)).isEqualTo(1);
    }
}

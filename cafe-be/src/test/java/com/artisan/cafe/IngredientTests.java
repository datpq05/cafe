package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IngredientTests extends OrderTestBase {

    private long managerId;
    private String managerToken;
    private long supplierId;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        managerId = fixtures.employee(Fixtures.unique("INV"), "quanly_kho", PASSWORD, null, "MANAGER");
        managerToken = fixtures.token("quanly_kho", PASSWORD);
        supplierId = fixtures.supplier(Fixtures.unique("NCC-ING"));
    }

    @Test
    void taoNguyenLieuCoTonDauBiTuChoiVaDoiDonViSauBienDongBiChan409() throws Exception {
        // Tạo nguyên liệu có tồn đầu != 0 -> 409 STOCK_DIRECT_EDIT
        mvc.perform(post("/api/admin/ingredients")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "code", Fixtures.unique("NL"),
                                "name", Fixtures.unique("Đường trắng"),
                                "kind", "RAW",
                                "unit", "g",
                                "onHand", 500))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STOCK_DIRECT_EDIT"));

        // Tạo nguyên liệu hợp lệ tồn 0
        String code = Fixtures.unique("NL");
        String name = Fixtures.unique("Trà xanh");
        JsonNode created = tree(mvc.perform(post("/api/admin/ingredients")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "code", code,
                                "name", name,
                                "kind", "RAW",
                                "unit", "g",
                                "minStock", 1000,
                                "wasteLimitPercent", 2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.onHand").value(0)));
        long ingId = created.get("id").asLong();

        // Cập nhật đơn vị nhập
        mvc.perform(put("/api/admin/ingredients/" + ingId + "/purchase-units")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("units", List.of(
                                Map.of("name", "kg", "factor", 1000))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchaseUnits[0].name").value("kg"));

        // Chưa có biến động -> đổi đơn vị kho g -> ml được
        mvc.perform(put("/api/admin/ingredients/" + ingId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "code", code,
                                "name", name,
                                "kind", "RAW",
                                "unit", "ml",
                                "minStock", 1000))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unit").value("ml"));

        // Phát sinh nhập kho -> lịch sử có tổng biến động bằng tồn và không cho đổi đơn vị nữa
        fixtures.receiveStock(managerId, supplierId, ingId, null, new BigDecimal("2500"), 100);

        mvc.perform(put("/api/admin/ingredients/" + ingId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "code", code,
                                "name", name,
                                "kind", "RAW",
                                "unit", "g",
                                "minStock", 1000))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INGREDIENT_UNIT_LOCKED"));

        JsonNode history = tree(mvc.perform(get("/api/admin/ingredients/" + ingId + "/movements")
                        .header("Authorization", managerToken))
                .andExpect(status().isOk()));
        assertThat(history.get("totalQuantity").decimalValue())
                .isEqualByComparingTo(history.get("currentOnHand").decimalValue());
    }

    @Test
    void locDungTrangThaiLowExpiringNegative() throws Exception {
        // LOW: on_hand (200) < min_stock (1000)
        long lowId = tree(mvc.perform(post("/api/admin/ingredients")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "code", Fixtures.unique("LOW"),
                                "name", Fixtures.unique("Sữa đặc"),
                                "kind", "RAW",
                                "unit", "g",
                                "minStock", 1000))))
                .andExpect(status().isCreated())).get("id").asLong();
        fixtures.receiveStock(managerId, supplierId, lowId, null, new BigDecimal("200"), 50);

        // EXPIRING: tồn >= minStock nhưng có lô hết hạn trong 3 ngày tới
        long expId = tree(mvc.perform(post("/api/admin/ingredients")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "code", Fixtures.unique("EXP"),
                                "name", Fixtures.unique("Kem tươi"),
                                "kind", "RAW",
                                "unit", "ml",
                                "minStock", 100))))
                .andExpect(status().isCreated())).get("id").asLong();
        long expDoc = owner.sql("""
                        INSERT INTO stock_documents (kind, supplier_id, created_by)
                        VALUES ('RECEIPT', ?, ?) RETURNING id
                        """).param(supplierId).param(managerId).query(Long.class).single();
        owner.sql("""
                        INSERT INTO stock_document_lines (document_id, ingredient_id, quantity, unit_price, expires_on)
                        VALUES (?, ?, 500, 60, business_date() + 3)
                        """).param(expDoc).param(expId).update();
        owner.sql("UPDATE stock_documents SET status = 'POSTED' WHERE id = ?").param(expDoc).update();

        // NEGATIVE: tồn âm khi bán thiếu
        long negId = tree(mvc.perform(post("/api/admin/ingredients")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "code", Fixtures.unique("NEG"),
                                "name", Fixtures.unique("Siro đào"),
                                "kind", "RAW",
                                "unit", "ml",
                                "minStock", 100))))
                .andExpect(status().isCreated())).get("id").asLong();
        long wasteDoc = owner.sql("""
                        INSERT INTO stock_documents (kind, reason, created_by)
                        VALUES ('WASTE', 'Hỏng do mất điện', ?) RETURNING id
                        """).param(managerId).query(Long.class).single();
        owner.sql("""
                        INSERT INTO stock_document_lines (document_id, ingredient_id, quantity)
                        VALUES (?, ?, 50)
                        """).param(wasteDoc).param(negId).update();
        owner.sql("UPDATE stock_documents SET status = 'POSTED', approved_by = ? WHERE id = ?")
                .param(managerId).param(wasteDoc).update();

        mvc.perform(get("/api/admin/ingredients").param("state", "LOW")
                        .header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id==" + lowId + ")].stockState")
                        .value(org.hamcrest.Matchers.hasItem("LOW")));

        mvc.perform(get("/api/admin/ingredients").param("state", "EXPIRING")
                        .header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id==" + expId + ")].stockState")
                        .value(org.hamcrest.Matchers.hasItem("EXPIRING")));

        mvc.perform(get("/api/admin/ingredients").param("state", "NEGATIVE")
                        .header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id==" + negId + ")].stockState")
                        .value(org.hamcrest.Matchers.hasItem("NEGATIVE")));
    }
}

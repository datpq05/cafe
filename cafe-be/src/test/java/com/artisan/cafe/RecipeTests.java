package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RecipeTests extends OrderTestBase {

    private String managerToken;
    private long mgrId;
    private long supplierId;
    private long coffeeId;
    private long milkId;
    private long sugarId;
    private long cupId;
    private long strawId;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        mgrId = fixtures.employee(Fixtures.unique("RCP"), "quanly_congthuc", PASSWORD, null, "MANAGER");
        managerToken = fixtures.token("quanly_congthuc", PASSWORD);
        supplierId = fixtures.supplier(Fixtures.unique("NCC"));

        // Nạp nguyên liệu với giá chuẩn để tính giá vốn Latte M mẫu:
        // Tại chỗ: 18*250 + 180*50 + 10*40 = 4500 + 9000 + 400 = 13.900đ
        // Mang đi: + 1*1800 + 1*350 = 16.050đ
        coffeeId = fixtures.ingredient(Fixtures.unique("NL01"), Fixtures.unique("Cà phê hạt"), "RAW", "g");
        milkId = fixtures.ingredient(Fixtures.unique("NL02"), Fixtures.unique("Sữa tươi"), "RAW", "ml");
        sugarId = fixtures.ingredient(Fixtures.unique("NL03"), Fixtures.unique("Đường"), "RAW", "g");
        cupId = fixtures.ingredient(Fixtures.unique("BB01"), Fixtures.unique("Ly nắp"), "PACKAGING", "pcs");
        strawId = fixtures.ingredient(Fixtures.unique("BB02"), Fixtures.unique("Ống hút"), "PACKAGING", "pcs");

        fixtures.receiveStock(mgrId, supplierId, coffeeId, null, new BigDecimal("5000"), 250);
        fixtures.receiveStock(mgrId, supplierId, milkId, null, new BigDecimal("20000"), 50);
        fixtures.receiveStock(mgrId, supplierId, sugarId, null, new BigDecimal("3000"), 40);
        fixtures.receiveStock(mgrId, supplierId, cupId, null, new BigDecimal("500"), 1800);
        fixtures.receiveStock(mgrId, supplierId, strawId, null, new BigDecimal("500"), 350);
    }

    @Test
    void congThucLatteMChoGiaVon13900TaiChoVa16050MangDiVaThayTheToanBo() throws Exception {
        long catId = fixtures.category(Fixtures.unique("RcpCat"));
        long prodId = fixtures.product(catId, Fixtures.unique("LTM"), "Latte M Mẫu");
        long varId = fixtures.variant(prodId, "M", 55_000);

        Map<String, Object> body = Map.of("items", List.of(
                Map.of("ingredientId", coffeeId, "quantity", new BigDecimal("18"), "appliesTo", "ALL"),
                Map.of("ingredientId", milkId, "quantity", new BigDecimal("180"), "appliesTo", "ALL"),
                Map.of("ingredientId", sugarId, "quantity", new BigDecimal("10"), "appliesTo", "ALL"),
                Map.of("ingredientId", cupId, "quantity", new BigDecimal("1"), "appliesTo", "TAKEAWAY"),
                Map.of("ingredientId", strawId, "quantity", new BigDecimal("1"), "appliesTo", "TAKEAWAY")));

        mvc.perform(put("/api/admin/variants/" + varId + "/recipe")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dineInCost").value(13_900))
                .andExpect(jsonPath("$.takeawayCost").value(16_050))
                .andExpect(jsonPath("$.items.length()").value(5));

        mvc.perform(get("/api/admin/products/" + prodId).header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants[0].dineInCost").value(13_900))
                .andExpect(jsonPath("$.variants[0].takeawayCost").value(16_050));

        // Lưu thay thế toàn bộ chỉ còn 2 dòng -> các dòng cũ không còn
        Map<String, Object> replaced = Map.of("items", List.of(
                Map.of("ingredientId", coffeeId, "quantity", new BigDecimal("20"), "appliesTo", "ALL"),
                Map.of("ingredientId", milkId, "quantity", new BigDecimal("150"), "appliesTo", "ALL")));

        mvc.perform(put("/api/admin/variants/" + varId + "/recipe")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(replaced)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.dineInCost").value(12_500));
        assertThat(count("SELECT count(*) FROM recipe_items WHERE variant_id = ?", varId)).isEqualTo(2);
    }

    @Test
    void giaVonDungGiaNhapGanNhatVaLamTronNuaDongLen() throws Exception {
        long category = fixtures.category(Fixtures.unique("Cost"));
        long product = fixtures.product(category, Fixtures.unique("COST"), "Giá vốn thử");
        long variant = fixtures.variant(product, "M", 16);
        long ingredient = fixtures.ingredient(Fixtures.unique("COST"), "Giá vốn lẻ", "RAW", "g");
        long purchaseUnit = owner.sql("""
                INSERT INTO purchase_units (ingredient_id, name, factor)
                VALUES (?, 'gói', 10) RETURNING id""").param(ingredient).query(Long.class).single();
        fixtures.receiveStock(mgrId, supplierId, ingredient, null, new BigDecimal("100"), 10);
        fixtures.receiveStock(mgrId, supplierId, ingredient, purchaseUnit, BigDecimal.ONE, 25);
        fixtures.recipe(variant, ingredient, new BigDecimal("1"), "ALL");
        fixtures.recipe(variant, ingredient, new BigDecimal("0.6"), "TAKEAWAY");

        mvc.perform(get("/api/admin/variants/{id}/recipe", variant).header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].lineCost").value(3))
                .andExpect(jsonPath("$.items[1].lineCost").value(2))
                .andExpect(jsonPath("$.dineInCost").value(3))
                .andExpect(jsonPath("$.takeawayCost").value(5))
                .andExpect(jsonPath("$.dineInCostPercent").value(18.8))
                .andExpect(jsonPath("$.takeawayCostPercent").value(31.3))
                .andExpect(jsonPath("$.dineInGrossProfit").value(13))
                .andExpect(jsonPath("$.takeawayGrossProfit").value(11));
        mvc.perform(get("/api/admin/variants/{id}/recipe", variant).header("Authorization", cashier))
                .andExpect(status().isForbidden());
    }

    @Test
    void tuChoiSoLuongAmHoacTrungNguyenLieuCungKenh() throws Exception {
        long catId = fixtures.category(Fixtures.unique("BadRcp"));
        long prodId = fixtures.product(catId, Fixtures.unique("BR"), "Món test lỗi công thức");
        long varId = fixtures.variant(prodId, "M", 40_000);

        // Lượng âm -> 400
        mvc.perform(put("/api/admin/variants/" + varId + "/recipe")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("items", List.of(
                                Map.of("ingredientId", coffeeId, "quantity", new BigDecimal("-5"), "appliesTo", "ALL"))))))
                .andExpect(status().isBadRequest());

        // Trùng nguyên liệu cùng kênh -> 400
        mvc.perform(put("/api/admin/variants/" + varId + "/recipe")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("items", List.of(
                                Map.of("ingredientId", coffeeId, "quantity", new BigDecimal("10"), "appliesTo", "ALL"),
                                Map.of("ingredientId", coffeeId, "quantity", new BigDecimal("12"), "appliesTo", "ALL"))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void monDangPhaGiuCongThucCuVaTyLeDuong50PhanTramTruKhoDung50PhanTram() throws Exception {
        long catId = fixtures.category(Fixtures.unique("ScaleCat"));
        long prodId = fixtures.product(catId, Fixtures.unique("SCL"), "Trà đường 50%");
        long varId = fixtures.variant(prodId, "M", 40_000);
        long sugarGroup = fixtures.optionGroup(Fixtures.unique("Đường"), "SUGAR", 0, 1);
        fixtures.attachOptionGroup(prodId, sugarGroup);
        long sugar50 = fixtures.optionValue(sugarGroup, "50%", 0);

        // Khai báo tỷ lệ đường 50% cho option_scales
        mvc.perform(put("/api/admin/option-values/" + sugar50 + "/recipe")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "items", List.of(),
                                "scales", List.of(Map.of("ingredientId", sugarId, "percent", 50))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scales[0].percent").value(50));

        // Đặt công thức ban đầu: 20g đường
        mvc.perform(put("/api/admin/variants/" + varId + "/recipe")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("items", List.of(
                                Map.of("ingredientId", sugarId, "quantity", new BigDecimal("20"), "appliesTo", "ALL"))))))
                .andExpect(status().isOk());

        BigDecimal before = owner.sql("SELECT on_hand FROM ingredients WHERE id = ?").param(sugarId)
                .query(BigDecimal.class).single();

        // Đơn 1 chọn 50% đường -> bắt đầu pha -> trừ 20 * 50% = 10g
        long order1 = createdId(takeaway(line(varId, 1, sugar50)));
        pay(order1);
        action(order1, "confirm", cashier).andExpect(status().isOk());
        action(order1, "start", barista).andExpect(status().isOk());

        BigDecimal after1 = owner.sql("SELECT on_hand FROM ingredients WHERE id = ?").param(sugarId)
                .query(BigDecimal.class).single();
        assertThat(before.subtract(after1)).isEqualByComparingTo("10.000");

        // Đổi công thức sang 30g đường -> món mới bắt đầu dùng công thức mới (30 * 50% = 15g)
        mvc.perform(put("/api/admin/variants/" + varId + "/recipe")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("items", List.of(
                                Map.of("ingredientId", sugarId, "quantity", new BigDecimal("30"), "appliesTo", "ALL"))))))
                .andExpect(status().isOk());

        long order2 = createdId(takeaway(line(varId, 1, sugar50)));
        pay(order2);
        action(order2, "confirm", cashier).andExpect(status().isOk());
        action(order2, "start", barista).andExpect(status().isOk());

        BigDecimal after2 = owner.sql("SELECT on_hand FROM ingredients WHERE id = ?").param(sugarId)
                .query(BigDecimal.class).single();
        assertThat(after1.subtract(after2)).isEqualByComparingTo("15.000");

        // Đơn 1 đã trừ vẫn giữ nguyên cost cũ (10g * 40đ = 400đ)
        assertThat(owner.sql("SELECT cost_amount FROM order_items WHERE order_id = ?").param(order1)
                .query(Long.class).single()).isEqualTo(400L);
    }
}

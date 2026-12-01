package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PromotionAdminTests extends OrderTestBase {

    private String managerToken;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        fixtures.employee(Fixtures.unique("PRM"), "quanly_km", PASSWORD, null, "MANAGER");
        managerToken = fixtures.token("quanly_km", PASSWORD);
    }

    @Test
    void taoDu6LoaiKhuyenMaiVoiRuleHopLe() throws Exception {
        List<Map<String, Object>> cases = List.of(
                promoBody("PERCENT", 15L, Map.of(), null, null),
                promoBody("FIXED", 20_000L, Map.of(), null, null),
                promoBody("BUY_X_GET_Y", null, Map.of("buyQty", 2, "getQty", 1), null, null),
                promoBody("FREE_TOPPING", null, Map.of("maxQty", 1, "optionValueIds", List.of(pearl)), null, null),
                promoBody("FREE_DRINK", null, Map.of("maxPrice", 45_000), null, null),
                promoBody("COMBO", null, Map.of(
                        "items", List.of(Map.of("variantId", latteM, "quantity", 1),
                                Map.of("variantId", teaVariant, "quantity", 1)),
                        "comboPrice", 85_000), null, null)
        );

        for (Map<String, Object> body : cases) {
            mvc.perform(post("/api/admin/promotions")
                            .header("Authorization", managerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(body)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.kind").value(body.get("kind")));
        }

        // Tạo khuyến mãi giờ vàng hợp lệ (14:00 - 17:00)
        Map<String, Object> happyHour = promoBody("PERCENT", 20L, Map.of(), "14:00:00", "17:00:00");
        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(happyHour)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.timeFrom").value("14:00:00"))
                .andExpect(jsonPath("$.timeTo").value("17:00:00"));
    }

    @Test
    void ruleSaiHoacGioQuaNuaDemBiChan400ChiRoTruong() throws Exception {
        // BUY_X_GET_Y thiếu buyQty -> 400 có fields['rule.buyQty']
        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(promoBody("BUY_X_GET_Y", null, Map.of("getQty", 1), null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['rule.buyQty']").exists());

        // COMBO thiếu comboPrice -> 400 có fields['rule.comboPrice']
        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(promoBody("COMBO", null,
                                Map.of("items", List.of(Map.of("variantId", latteM, "quantity", 1))), null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['rule.comboPrice']").exists());

        // PERCENT > 100 -> 400 có fields.value
        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(promoBody("PERCENT", 120L, Map.of(), null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.value").exists());

        // Giờ kết thúc trước giờ bắt đầu (22:00 -> 02:00) -> 400 có fields.timeTo
        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(promoBody("PERCENT", 10L, Map.of(), "22:00:00", "02:00:00"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.timeTo").exists());
    }

    @Test
    void khuyenMaiDaCoNguoiDungChanDoiLoaiGiaTriNhungChoTatHoacGiaHan() throws Exception {
        Map<String, Object> body = promoBody("PERCENT", 10L, Map.of(), null, null);
        JsonNode created = tree(mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()));
        long promoId = created.get("id").asLong();

        // Đánh dấu đã có 1 lượt dùng
        owner.sql("UPDATE promotions SET used_count = 1 WHERE id = ?").param(promoId).update();

        // Đổi giá trị từ 10 -> 25 -> 409 PROMOTION_IN_USE
        Map<String, Object> changeVal = promoBody("PERCENT", 25L, Map.of(), null, null);
        changeVal.put("code", body.get("code"));
        mvc.perform(put("/api/admin/promotions/" + promoId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(changeVal)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROMOTION_IN_USE"));

        // Đổi loại sang FIXED -> 409 PROMOTION_IN_USE
        Map<String, Object> changeKind = promoBody("FIXED", 10_000L, Map.of(), null, null);
        changeKind.put("code", body.get("code"));
        mvc.perform(put("/api/admin/promotions/" + promoId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(changeKind)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROMOTION_IN_USE"));

        // Gia hạn endsAt (giữ nguyên kind, value, rule) -> 200
        Map<String, Object> extend = promoBody("PERCENT", 10L, Map.of(), null, null);
        extend.put("code", body.get("code"));
        extend.put("endsAt", OffsetDateTime.now().plusDays(60).toString());
        mvc.perform(put("/api/admin/promotions/" + promoId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(extend)))
                .andExpect(status().isOk());

        // Tắt bằng PATCH /active -> 200
        mvc.perform(patch("/api/admin/promotions/" + promoId + "/active")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mvc.perform(get("/api/admin/promotions").header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    private static Map<String, Object> promoBody(String kind, Long value, Map<String, Object> rule,
                                                 String timeFrom, String timeTo) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", Fixtures.unique("KM"));
        body.put("name", "KM " + kind);
        body.put("kind", kind);
        if (value != null) {
            body.put("value", value);
        }
        body.put("rule", rule);
        body.put("minOrder", 0);
        body.put("forDineIn", true);
        body.put("forTakeaway", true);
        body.put("startsAt", OffsetDateTime.now().minusDays(1).toString());
        body.put("endsAt", OffsetDateTime.now().plusDays(10).toString());
        if (timeFrom != null) {
            body.put("timeFrom", timeFrom);
        }
        if (timeTo != null) {
            body.put("timeTo", timeTo);
        }
        body.put("active", true);
        return body;
    }
}

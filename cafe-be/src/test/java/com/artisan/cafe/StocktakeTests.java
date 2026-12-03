package com.artisan.cafe;

import com.artisan.cafe.dto.response.RealtimeStatusResponse;
import com.artisan.cafe.support.Fixtures;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StocktakeTests extends OrderTestBase {

    @MockitoSpyBean
    SimpMessagingTemplate messagingSpy;

    private long managerId;
    private String managerToken;
    private long serverId;
    private String serverToken;
    private String baristaCode;
    private String managerCode;
    private String managerPin;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        managerCode = Fixtures.unique("MGR-STK");
        managerPin = "112233";
        managerId = fixtures.employee(managerCode, "quanly_kiem", PASSWORD, managerPin, "MANAGER");
        managerToken = fixtures.token("quanly_kiem", PASSWORD);

        // Nhân viên có STOCK_MANAGE nhưng không có STOCK_APPROVE (dùng role riêng)
        long noApproveRole = fixtures.role(Fixtures.unique("STOCK_CLERK"));
        fixtures.permission(noApproveRole, "STOCK_MANAGE", false);
        serverId = fixtures.employee(Fixtures.unique("CLK"), "thukho_no_approve", PASSWORD, null);
        owner.sql("INSERT INTO employee_roles (employee_id, role_id) VALUES (?, ?)").param(serverId).param(noApproveRole).update();
        serverToken = fixtures.token("thukho_no_approve", PASSWORD);

        baristaCode = Fixtures.unique("BAR-PIN");
    }

    @Test
    void tiLeHaoHutLamTronHalfUpSoVoiNguongTruocKhiLamTronVaKhongChiaChoKhong() throws Exception {
        long supplier = fixtures.supplier(Fixtures.unique("NCC-LOSS"));
        long ingredient = fixtures.ingredient(Fixtures.unique("LOSS"), Fixtures.unique("Matcha"), "RAW", "g");
        long empty = fixtures.ingredient(Fixtures.unique("EMPTY"), Fixtures.unique("Cacao"), "RAW", "g");
        long fractional = fixtures.ingredient(Fixtures.unique("FRACTION"), Fixtures.unique("Bột"), "RAW", "g");
        fixtures.receiveStock(managerId, supplier, ingredient, null, new BigDecimal("20000"), 1);

        long atLimit = draftCount(ingredient, 19600);
        mvc.perform(post("/api/admin/stock-documents/" + atLimit + "/submit")
                        .header("Authorization", serverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actualLossPercent").value(2))
                .andExpect(jsonPath("$.overLossLimit").value(false));

        // 401/20000 = 2,005%; làm tròn nửa lên (2,01%).
        long half = draftCount(ingredient, 19599);
        mvc.perform(post("/api/admin/stock-documents/" + half + "/submit")
                        .header("Authorization", serverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actualLossPercent").value(2.01))
                .andExpect(jsonPath("$.overLossLimit").value(true));

        fixtures.receiveStock(managerId, supplier, ingredient, null, new BigDecimal("30000"), 1);
        long justOver = draftCount(ingredient, 48998);
        mvc.perform(post("/api/admin/stock-documents/" + justOver + "/submit")
                        .header("Authorization", serverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actualLossPercent").value(2))
                .andExpect(jsonPath("$.overLossLimit").value(true)); // 2,004% > 2% dù hiển thị 2,00.

        long noValue = draftCount(empty, 0);
        mvc.perform(post("/api/admin/stock-documents/" + noValue + "/submit")
                        .header("Authorization", serverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actualLossPercent").doesNotExist())
                .andExpect(jsonPath("$.overLossLimit").doesNotExist());

        fixtures.receiveStock(managerId, supplier, fractional, null, BigDecimal.ONE, 1);
        fixtures.receiveStock(managerId, supplier, fractional, null, new BigDecimal("3"), 0);
        long halfDong = draftCount(fractional, 2);
        mvc.perform(post("/api/admin/stock-documents/" + halfDong + "/submit")
                        .header("Authorization", serverToken))
                .andExpect(status().isOk())
                // Thiếu 2/4 của 1 VND: làm tròn 0,5 VND thành 1 VND trước khi tính %.
                .andExpect(jsonPath("$.actualLossPercent").value(100));
    }

    private long draftCount(long ingredient, int quantity) throws Exception {
        return tree(mvc.perform(post("/api/admin/stock-documents")
                        .header("Authorization", serverToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("kind", "COUNT",
                                "lines", List.of(Map.of("ingredientId", ingredient, "actualQuantity", quantity))))))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    @Test
    void khoaSoDemSauGuiVaDieuChinhCoNhatKyKhongLoSnapshot() throws Exception {
        long supplier = fixtures.supplier(Fixtures.unique("NCC-R1"));
        long ingredient = fixtures.ingredient(Fixtures.unique("ING-R1"), Fixtures.unique("Kho"), "RAW", "g");
        fixtures.receiveStock(managerId, supplier, ingredient, null, new BigDecimal("100"), 1);
        long id = draftCount(ingredient, 90);
        long line = count("SELECT id FROM stock_document_lines WHERE document_id = ?", id);
        assertThat(count("SELECT count(*) FROM audit_log WHERE old_value::text LIKE '%system_quantity%'"
                + " OR new_value::text LIKE '%system_quantity%'")).isZero();
        mvc.perform(post("/api/admin/stock-documents/" + id + "/submit").header("Authorization", serverToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lines[0].systemQuantity").value(100));
        mvc.perform(put("/api/admin/stock-documents/" + id).header("Authorization", serverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("kind", "COUNT", "lines",
                                List.of(Map.of("id", line, "ingredientId", ingredient, "actualQuantity", 100))))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STOCK_DOC_LOCKED"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> owner.sql(
                "UPDATE stock_document_lines SET actual_quantity = 100 WHERE id = ?").param(line).update())
                .hasMessageContaining("STOCK_DOC_LOCKED");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> owner.sql(
                "UPDATE stock_documents SET status = 'DRAFT' WHERE id = ?").param(id).update())
                .hasMessageContaining("STOCK_DOC_LOCKED");

        var adjustment = Map.of("kind", "ADJUSTMENT", "reason", "Sửa sai kiểm kho",
                "lines", List.of(Map.of("ingredientId", ingredient, "quantity", -10)));
        long adjustmentId = tree(mvc.perform(post("/api/admin/stock-documents").header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(adjustment))).andExpect(status().isCreated())).path("id").asLong();
        mvc.perform(post("/api/admin/stock-documents/" + adjustmentId + "/post")
                        .header("Authorization", managerToken).header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM audit_log WHERE module = 'stock_adjustment' AND employee_id = ? "
                        + "AND old_value->>'on_hand' = '100.000' AND new_value->>'on_hand' = '90.000' "
                        + "AND new_value->>'reason' = 'Sửa sai kiểm kho'", managerId)).isEqualTo(1);
    }

    @Test
    void kiemKhoLechThieuNguyenNhanTrungDongQuyenDuyetVaBanThemSauKhiDem() throws Exception {
        long supId = fixtures.supplier(Fixtures.unique("NCC-STK"));
        long ingId = fixtures.ingredient(Fixtures.unique("STK-ING"), Fixtures.unique("Matcha"), "RAW", "g");
        owner.sql("UPDATE ingredients SET min_stock = 500, waste_limit_percent = 5 WHERE id = ?").param(ingId).update();
        fixtures.receiveStock(managerId, supId, ingId, null, new BigDecimal("1000"), 100);

        // Trùng nguyên liệu trong phiếu kiểm -> 400
        mvc.perform(post("/api/admin/stock-documents")
                        .header("Authorization", serverToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "kind", "COUNT",
                                "lines", List.of(
                                        Map.of("ingredientId", ingId, "actualQuantity", 900),
                                        Map.of("ingredientId", ingId, "actualQuantity", 900))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        // Lập phiếu kiểm đếm thực tế 900g (tồn hệ thống lúc đếm là 1000g -> lệch -100g) không ghi lý do
        JsonNode countDraft = tree(mvc.perform(post("/api/admin/stock-documents")
                        .header("Authorization", serverToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "kind", "COUNT",
                                "lines", List.of(Map.of("ingredientId", ingId, "actualQuantity", 900))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lines[0].systemQuantity").doesNotExist())
                .andExpect(jsonPath("$.actualLossPercent").doesNotExist())
                .andExpect(jsonPath("$.overLossLimit").doesNotExist()));
        long countId = countDraft.get("id").asLong();
        long lineId = countDraft.get("lines").get(0).get("id").asLong();
        mvc.perform(get("/api/admin/stock-documents/" + countId).header("Authorization", serverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].systemQuantity").doesNotExist())
                .andExpect(jsonPath("$.actualLossPercent").doesNotExist());

        // Người không có STOCK_APPROVE tự duyệt -> 403
        mvc.perform(post("/api/admin/stock-documents/" + countId + "/post")
                        .header("Authorization", serverToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());

        // Bán thêm 200g sau khi đếm (tồn còn 800g)
        long catId = fixtures.category(Fixtures.unique("StkCat"));
        long prodId = fixtures.product(catId, Fixtures.unique("MK"), "Matcha đá");
        long varId = fixtures.variant(prodId, "M", 50_000);
        fixtures.recipe(varId, ingId, new BigDecimal("200"), "ALL");
        long orderId = createdId(takeaway(line(varId, 1)));
        pay(orderId);
        action(orderId, "confirm", cashier).andExpect(status().isOk());
        action(orderId, "start", barista).andExpect(status().isOk());

        // Quản lý duyệt khi chưa có nguyên nhân -> 409 STOCK_LINE_INVALID
        mvc.perform(post("/api/admin/stock-documents/" + countId + "/post")
                        .header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STOCK_LINE_INVALID"));

        // Sửa phiếu kiểm bổ sung lý do (khớp mã dòng -> giữ nguyên systemQuantity = 1000)
        mvc.perform(put("/api/admin/stock-documents/" + countId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "kind", "COUNT",
                                "lines", List.of(Map.of("id", lineId, "ingredientId", ingId,
                                        "actualQuantity", 900, "reason", "Rơi vãi khi pha"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].systemQuantity").doesNotExist());

        mvc.perform(post("/api/admin/stock-documents/" + countId + "/submit")
                        .header("Authorization", serverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actualLossPercent").value(10))
                .andExpect(jsonPath("$.lossLimitPercent").value(2))
                .andExpect(jsonPath("$.overLossLimit").value(true))
                .andExpect(jsonPath("$.lines[0].systemQuantity").value(1000));

        // Chốt phiếu kiểm: chỉ trừ chênh lệch lúc đếm (-100g) -> tồn còn 800 - 100 = 700g
        mvc.perform(post("/api/admin/stock-documents/" + countId + "/post")
                        .header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.actualLossPercent").value(10));

        assertThat(owner.sql("SELECT on_hand FROM ingredients WHERE id = ?").param(ingId)
                .query(BigDecimal.class).single()).isEqualByComparingTo("700.000");

        // Quyền qua PIN không còn hợp lệ; nhân viên có quyền trực tiếp lập phiếu.
        mvc.perform(post("/api/admin/stock-documents")
                        .header("Authorization", barista)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "kind", "WASTE", "reason", "Hỏng do nhiệt độ",
                                "lines", List.of(Map.of("ingredientId", ingId, "quantity", 300))))))
                .andExpect(status().isForbidden());

        long wasteId = tree(mvc.perform(post("/api/admin/stock-documents")
                        .header("Authorization", serverToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "kind", "WASTE",
                                "reason", "Hỏng do nhiệt độ",
                                "lines", List.of(Map.of("ingredientId", ingId, "quantity", 300))))))
                .andExpect(status().isCreated())).get("id").asLong();
        assertThat(owner.sql("SELECT created_by FROM stock_documents WHERE id = ?").param(wasteId)
                .query(Long.class).single()).isEqualTo(serverId);

        mvc.perform(post("/api/admin/stock-documents/" + wasteId + "/post")
                        .header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTED"));

        // Kiểm tra báo cáo hao hụt tháng hiện tại: (100 + 300) / 200 = 200% > định mức 5% -> overLimit = true
        String month = YearMonth.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString();
        mvc.perform(get("/api/admin/stock/waste-report").param("month", month)
                        .header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.ingredientId==" + ingId + ")].overLimit")
                        .value(org.hamcrest.Matchers.hasItem(true)));

        // Cảnh báo realtime tồn thấp tới /topic/staff/inventory
        verify(messagingSpy, atLeastOnce()).convertAndSend(
                eq("/topic/staff/inventory"),
                argThat((Object p) -> p instanceof RealtimeStatusResponse r
                        && r.getId() == ingId && "LOW".equals(r.getStatus())));
    }
}

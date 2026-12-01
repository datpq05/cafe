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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReceiptTests extends OrderTestBase {

    private String managerToken;
    private String register;
    private long shiftId;
    private long milkId;
    private long cartonUnitId;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        long mgrId = fixtures.employee(Fixtures.unique("RCV"), "quanly_nhap", PASSWORD, null, "MANAGER");
        managerToken = fixtures.token("quanly_nhap", PASSWORD);
        register = Fixtures.unique("POS-INV");
        shiftId = fixtures.openCashShift(mgrId, register, 2_000_000);

        milkId = fixtures.ingredient(Fixtures.unique("MILK"), Fixtures.unique("Sữa tươi 12L"), "RAW", "ml");
        owner.sql("UPDATE ingredients SET min_stock = 10000 WHERE id = ?").param(milkId).update();
        cartonUnitId = fixtures.purchaseUnit(milkId, "Thùng 12 lít", new BigDecimal("12000"));
    }

    @Test
    void nhap4ThungSuaTraNgayMotPhanVaTraHangVaThanhToanCongNo() throws Exception {
        // Tạo nhà cung cấp qua API
        long supplierId = tree(mvc.perform(post("/api/admin/suppliers")
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "name", Fixtures.unique("NCC Sữa"),
                                "phone", "0909123456",
                                "paymentTermDays", 7))))
                .andExpect(status().isCreated())).get("id").asLong();

        // Phiếu nháp 4 thùng sữa 12 lít giá 408.000đ/thùng -> tổng 1.632.000đ, tồn +48.000 ml
        Map<String, Object> receiptBody = Map.of(
                "kind", "RECEIPT",
                "supplierId", supplierId,
                "invoiceNo", "HD-001",
                "lines", List.of(Map.of(
                        "ingredientId", milkId,
                        "purchaseUnitId", cartonUnitId,
                        "quantity", 4,
                        "unitPrice", 408_000)));
        JsonNode draft = tree(mvc.perform(post("/api/admin/stock-documents")
                        .header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(receiptBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT")));
        long docId = draft.get("id").asLong();

        // Ghi phiếu và trả ngay 632.000đ tiền mặt từ ca két đang mở -> còn nợ 1.000.000đ
        Map<String, Object> postBody = new LinkedHashMap<>();
        postBody.put("payNow", true);
        postBody.put("amount", 632_000);
        postBody.put("fund", "CASH");
        postBody.put("cashShiftId", shiftId);
        postBody.put("note", "Trả ngay một phần phiếu nhập");

        mvc.perform(post("/api/admin/stock-documents/" + docId + "/post")
                        .header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(postBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.totalAmount").value(1_632_000));

        // Tồn tăng 48.000 ml, giá trị tăng 1.632.000đ
        mvc.perform(get("/api/admin/ingredients/" + milkId).header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onHand").value(48_000))
                .andExpect(jsonPath("$.stockValue").value(1_632_000));

        // Sửa phiếu đã ghi -> 409 STOCK_DOC_LOCKED
        mvc.perform(put("/api/admin/stock-documents/" + docId)
                        .header("Authorization", managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(receiptBody)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STOCK_DOC_LOCKED"));

        // Trả hàng 1 thùng (408.000đ) -> tồn giảm còn 36.000 ml, công nợ giảm còn 592.000đ
        long returnId = tree(mvc.perform(post("/api/admin/stock-documents")
                        .header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "kind", "RETURN",
                                "supplierId", supplierId,
                                "reason", "Thùng móp",
                                "lines", List.of(Map.of(
                                        "ingredientId", milkId,
                                        "purchaseUnitId", cartonUnitId,
                                        "quantity", 1,
                                        "unitPrice", 408_000))))))
                .andExpect(status().isCreated())).get("id").asLong();

        mvc.perform(post("/api/admin/stock-documents/" + returnId + "/post")
                        .header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTED"));

        mvc.perform(get("/api/admin/ingredients/" + milkId).header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onHand").value(36_000));

        // Công nợ hiện tại = 1.632.000 - 408.000 - 632.000 = 592.000đ
        mvc.perform(get("/api/admin/suppliers/debts").header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + supplierId + ")].debt")
                        .value(org.hamcrest.Matchers.hasItem(592_000)));

        // Trả nốt công nợ 592.000đ qua chuyển khoản -> nợ về 0
        mvc.perform(post("/api/admin/suppliers/" + supplierId + "/payments")
                        .header("Authorization", managerToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "amount", 592_000,
                                "fund", "BANK",
                                "note", "Thanh toán nốt công nợ"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remainingDebt").value(0));
    }

    @Test
    void goiYNhapTinhTheoMucDung7NgayCongToiThieuTruTonLamTronLenDonViNhap() throws Exception {
        // Tạo nguyên liệu có min_stock = 15.000g, đơn vị nhập bao 10.000g, tồn = 8.000g
        // Bán 5.000g trong 7 ngày -> cần = 5.000 + 15.000 - 8.000 = 12.000g -> làm tròn lên bao 10.000g = 2 bao
        long beanId = fixtures.ingredient(Fixtures.unique("BEAN"), Fixtures.unique("Hạt Arabica"), "RAW", "g");
        owner.sql("UPDATE ingredients SET min_stock = 15000 WHERE id = ?").param(beanId).update();
        fixtures.purchaseUnit(beanId, "Bao 10kg", new BigDecimal("10000"));
        long supId = fixtures.supplier(Fixtures.unique("NCC-SUG"));
        fixtures.receiveStock(cashierId, supId, beanId, null, new BigDecimal("13000"), 200);

        long catId = fixtures.category(Fixtures.unique("SugCat"));
        long prodId = fixtures.product(catId, Fixtures.unique("SUG"), "Cà phê gợi ý");
        long varId = fixtures.variant(prodId, "M", 45_000);
        fixtures.recipe(varId, beanId, new BigDecimal("5000"), "ALL");
        long orderId = createdId(takeaway(line(varId, 1)));
        pay(orderId);
        action(orderId, "confirm", cashier).andExpect(status().isOk());
        action(orderId, "start", barista).andExpect(status().isOk());

        JsonNode suggestions = tree(mvc.perform(get("/api/admin/ingredients/suggestions")
                        .header("Authorization", managerToken))
                .andExpect(status().isOk()));
        JsonNode found = null;
        for (JsonNode row : suggestions) {
            if (row.get("ingredientId").asLong() == beanId) {
                found = row;
                break;
            }
        }
        assertThat(found).isNotNull();
        assertThat(found.get("usage7d").decimalValue()).isEqualByComparingTo("5000");
        assertThat(found.get("neededBaseQty").decimalValue()).isEqualByComparingTo("12000");
        assertThat(found.get("suggestedPurchaseQty").decimalValue()).isEqualByComparingTo("2");
    }
}

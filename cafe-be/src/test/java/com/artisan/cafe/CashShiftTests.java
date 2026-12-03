package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.util.LinkedHashMap;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CashShiftTests extends OrderTestBase {

    private long managerId;
    private String manager;
    private long exact189800Variant;
    private long exact148000Variant;

    @BeforeAll
    void initActors() throws Exception {
        seedCatalog();
        managerId = fixtures.employee(Fixtures.unique("MGR"), "quanly_ca", PASSWORD, "1234", "MANAGER");
        manager = fixtures.token("quanly_ca", PASSWORD);
        long cat = fixtures.category(Fixtures.unique("CaKet"));
        long prod = fixtures.product(cat, Fixtures.unique("CK"), "Món kiểm thử ca");
        exact189800Variant = fixtures.variant(prod, "M", 189_800);
        exact148000Variant = fixtures.variant(prod, "L", 148_000);
    }

    @Test
    void thanhToanDuTuDongXacNhanKhongXacNhanKhiMoiThuMotPhan() throws Exception {
        String reg = Fixtures.unique("POS");
        fixtures.openCashShift(cashierId, reg, 0);
        long orderId = createdId(takeaway(line(latteM, 1)));
        send("/api/pos/orders/" + orderId + "/payments", cashier,
                cashPay(20_000, 20_000, reg), UUID.randomUUID()).andExpect(status().isCreated());
        mvc.perform(get("/api/pos/orders/{id}", orderId).header("Authorization", cashier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
        send("/api/pos/orders/" + orderId + "/payments", cashier,
                cashPay(35_000, 35_000, reg), UUID.randomUUID()).andExpect(status().isCreated());
        mvc.perform(get("/api/pos/orders/{id}", orderId).header("Authorization", cashier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
    }

    @Test
    void thuTienMatKhiChuaCoCaBiTuChoi409() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        String reg = Fixtures.unique("POS");

        send("/api/pos/orders/" + orderId + "/payments", cashier,
                cashPay(55_000, 55_000, reg), UUID.randomUUID())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_SHIFT_CLOSED"));
    }

    @Test
    void moCaBanHangHoanChiChotCaVaDuyetTheoCanvas() throws Exception {
        String reg = Fixtures.unique("POS");
        JsonNode opened = tree(send("/api/pos/cash-shifts", cashier,
                openShiftBody(reg, 1_000_000), UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.openingCash").value(1_000_000)));
        long shiftId = opened.get("id").asLong();

        // Bán tiền mặt 1.480.000đ (10 x 148.000đ)
        long orderId = createdId(takeaway(line(exact148000Variant, 10)));
        JsonNode payment = tree(send("/api/pos/orders/" + orderId + "/payments", cashier,
                cashPay(1_480_000, 1_500_000, reg), UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.changeDue").value(20_000))
                .andExpect(jsonPath("$.status").value("PAID")));

        // Hoàn 55.000đ và chi 120.000đ từ két ca này
        fixtures.refundCash(cashierId, managerId, payment.get("id").asLong(), shiftId, 55_000, "Hoàn một phần");
        fixtures.cashOut(cashierId, shiftId, 120_000, "Mua đá");

        // Kiểm tra số tạm tính trước khi chốt: 1.000.000 + 1.480.000 - 55.000 - 120.000 = 2.305.000
        mvc.perform(get("/api/pos/cash-shifts/current").param("register", reg)
                        .header("Authorization", cashier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expectedCash").value(2_305_000))
                .andExpect(jsonPath("$.cashSales").value(1_480_000))
                .andExpect(jsonPath("$.cashRefunds").value(55_000))
                .andExpect(jsonPath("$.cashOut").value(120_000));

        // Chốt ca với 2.290.000đ và có lý do -> phải có 2.305.000đ, lệch -15.000đ
        send("/api/pos/cash-shifts/" + shiftId + "/close", cashier,
                closeShiftBody(2_290_000, "Thiếu tiền lẻ cuối ca", 1_000_000L, managerId), UUID.randomUUID())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.expectedCash").value(2_305_000))
                .andExpect(jsonPath("$.countedCash").value(2_290_000))
                .andExpect(jsonPath("$.difference").value(-15_000));

        // Người mở ca (CASHIER, không có CASH_APPROVE) tự duyệt lệch -> 403
        send("/api/pos/cash-shifts/" + shiftId + "/approve", cashier, null, null)
                .andExpect(status().isForbidden());

        // Quản lý có CASH_APPROVE duyệt ca -> APPROVED
        send("/api/pos/cash-shifts/" + shiftId + "/approve", manager, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvedBy").value(managerId));
    }

    @Test
    void chotCaLechTu10000KhongLyDoBiChanVaCanhBaoDonTaiChoChuaThu() throws Exception {
        String reg = Fixtures.unique("POS");
        long shiftId = tree(send("/api/pos/cash-shifts", cashier,
                openShiftBody(reg, 500_000), UUID.randomUUID())
                .andExpect(status().isCreated())).get("id").asLong();

        // Tạo 1 đơn tại chỗ chưa thanh toán để kiểm tra cảnh báo khi chốt ca
        long tableId = newTable();
        JsonNode openOrder = created(dineIn(tableId, line(latteM, 1)));
        String openOrderCode = openOrder.get("code").asString();

        // Lệch -10.000đ không lý do -> 409 CASH_REASON_REQUIRED
        send("/api/pos/cash-shifts/" + shiftId + "/close", cashier,
                closeShiftBody(490_000, null, 0L, null), UUID.randomUUID())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_REASON_REQUIRED"));

        // Có lý do -> chốt được và cảnh báo danh sách đơn tại chỗ chưa thu
        UUID closeKey = UUID.randomUUID();
        JsonNode closed = tree(send("/api/pos/cash-shifts/" + shiftId + "/close", cashier,
                closeShiftBody(490_000, "Đếm lại thiếu 10k", 0L, null), closeKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.difference").value(-10_000)));
        assertThat(closed.get("unpaidDineInOrders").toString()).contains(openOrderCode);

        // Phát lại đúng Idempotency-Key -> trả cùng kết quả
        send("/api/pos/cash-shifts/" + shiftId + "/close", cashier,
                closeShiftBody(490_000, "Đếm lại thiếu 10k", 0L, null), closeKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(shiftId));
    }

    @Test
    void thuTienMat189800KhachDua200000Thoi10200VaIdempotent() throws Exception {
        String reg = Fixtures.unique("POS");
        send("/api/pos/cash-shifts", cashier, openShiftBody(reg, 1_000_000), UUID.randomUUID())
                .andExpect(status().isCreated());

        long orderId = createdId(takeaway(line(exact189800Variant, 1)));
        UUID payKey = UUID.randomUUID();

        JsonNode first = tree(mvc.perform(post("/api/pos/orders/" + orderId + "/payments")
                        .header("Authorization", cashier)
                        .header("Idempotency-Key", payKey.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(cashPay(189_800, 200_000, reg))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(189_800))
                .andExpect(jsonPath("$.tendered").value(200_000))
                .andExpect(jsonPath("$.changeDue").value(10_200))
                .andExpect(jsonPath("$.orderPaymentStatus").value("PAID")));

        JsonNode replay = tree(mvc.perform(post("/api/pos/orders/" + orderId + "/payments")
                        .header("Authorization", cashier)
                        .header("Idempotency-Key", payKey.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(cashPay(189_800, 200_000, reg))))
                .andExpect(status().isCreated()));

        assertThat(replay.get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");
    }

    private static Map<String, Object> openShiftBody(String register, long openingCash) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("register", register);
        body.put("openingCash", openingCash);
        return body;
    }

    private static Map<String, Object> closeShiftBody(long countedCash, String reason, Long leftForNext, Long handedTo) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("countedCash", countedCash);
        if (reason != null) {
            body.put("reason", reason);
        }
        if (leftForNext != null) {
            body.put("leftForNext", leftForNext);
        }
        if (handedTo != null) {
            body.put("handedTo", handedTo);
        }
        return body;
    }

    private static Map<String, Object> cashPay(long amount, long tendered, String register) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("method", "CASH");
        body.put("amount", amount);
        body.put("tendered", tendered);
        body.put("register", register);
        return body;
    }
}

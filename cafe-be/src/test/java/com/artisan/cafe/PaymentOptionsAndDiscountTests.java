package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import com.artisan.cafe.utils.MoneySplit;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PaymentOptionsAndDiscountTests extends OrderTestBase {

    private static final String TMN = "TESTTMN1";
    private static final String SECRET = "TESTSECRETKEY0123456789ABCDEF0123456789";
    private static final HttpServer MOCK_VNPAY;
    private static final AtomicReference<Map<String, Object>> MOCK_QUERY_RESPONSE = new AtomicReference<>();

    static {
        try {
            MOCK_VNPAY = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            MOCK_VNPAY.createContext("/merchant_webapi/api/transaction", exchange -> {
                byte[] reqBytes = exchange.getRequestBody().readAllBytes();
                @SuppressWarnings("unchecked")
                Map<String, Object> req = new tools.jackson.databind.json.JsonMapper().readValue(reqBytes, Map.class);
                Map<String, Object> resp = new LinkedHashMap<>(MOCK_QUERY_RESPONSE.get());
                resp.putIfAbsent("vnp_ResponseId", "RES-" + UUID.randomUUID().toString().substring(0, 8));
                resp.putIfAbsent("vnp_Command", req.get("vnp_Command"));
                resp.putIfAbsent("vnp_TmnCode", TMN);
                resp.putIfAbsent("vnp_TxnRef", req.get("vnp_TxnRef"));
                resp.putIfAbsent("vnp_OrderInfo", req.get("vnp_OrderInfo"));
                resp.putIfAbsent("vnp_PromotionCode", "");
                resp.putIfAbsent("vnp_PromotionAmount", "");
                String data = String.join("|",
                        s(resp.get("vnp_ResponseId")), s(resp.get("vnp_Command")), s(resp.get("vnp_ResponseCode")),
                        s(resp.get("vnp_Message")), s(resp.get("vnp_TmnCode")), s(resp.get("vnp_TxnRef")),
                        s(resp.get("vnp_Amount")), s(resp.get("vnp_BankCode")), s(resp.get("vnp_PayDate")),
                        s(resp.get("vnp_TransactionNo")), s(resp.get("vnp_TransactionType")), s(resp.get("vnp_TransactionStatus")),
                        s(resp.get("vnp_OrderInfo")), s(resp.get("vnp_PromotionCode")), s(resp.get("vnp_PromotionAmount")));
                resp.put("vnp_SecureHash", com.artisan.cafe.utils.VnpaySigner.hmacSha512Hex(SECRET, data));
                byte[] out = new tools.jackson.databind.json.JsonMapper().writeValueAsBytes(resp);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, out.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(out);
                }
            });
            MOCK_VNPAY.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void vnpayProps(DynamicPropertyRegistry r) {
        r.add("app.vnpay.tmn-code", () -> TMN);
        r.add("app.vnpay.hash-secret", () -> SECRET);
        r.add("app.vnpay.api-url", () -> "http://127.0.0.1:" + MOCK_VNPAY.getAddress().getPort()
                + "/merchant_webapi/api/transaction");
    }

    private String managerCode;
    private String managerPin;
    private String managerToken;
    private long managerId;
    private String register;
    private long exact189800;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        managerCode = Fixtures.unique("MGR");
        managerPin = "654321";
        String username = Fixtures.unique("mgr");
        managerId = fixtures.employee(managerCode, username, PASSWORD, managerPin, "MANAGER");
        managerToken = fixtures.token(username, PASSWORD);
        register = Fixtures.unique("POS");
        fixtures.openCashShift(cashierId, register, 1_000_000);
        long cat = fixtures.category(Fixtures.unique("US3"));
        long prod = fixtures.product(cat, Fixtures.unique("P"), "Combo 189.8k");
        exact189800 = fixtures.variant(prod, "M", 189_800);
    }

    @AfterAll
    void stopMock() {
        MOCK_VNPAY.stop(0);
    }

    @Test
    void chiaDeuPhanDuVaoPhanDauVaThuNhieuHinhThuc() throws Exception {
        // Chia đều 189.800đ cho 3 người: phần dư 2đ vào phần đầu -> [63268, 63266, 63266]
        List<Long> split = MoneySplit.splitEqual(189_800, 3);
        assertThat(split).containsExactly(63_268L, 63_266L, 63_266L);
        assertThat(split.stream().mapToLong(Long::longValue).sum()).isEqualTo(189_800L);

        // Thu 100.000đ tiền mặt + 89.800đ thẻ -> PAID
        long orderId = createdId(takeaway(line(exact189800, 1)));
        send("/api/pos/orders/" + orderId + "/payments", cashier,
                Map.of("method", "CASH", "amount", 100_000, "tendered", 100_000, "register", register),
                UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderPaymentStatus").value("UNPAID"));

        send("/api/pos/orders/" + orderId + "/payments", cashier,
                Map.of("method", "CARD", "amount", 89_800),
                UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderPaymentStatus").value("PAID"));
    }

    @Test
    void huyGiaoDichVnpayChoSauTraCuuDeThuTienMat() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        JsonNode created = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        long paymentId = created.get("paymentId").asLong();
        String txnRef = created.get("txnRef").asString();

        // Chưa trả tại VNPAY -> hủy giao dịch PENDING thành FAILED, sau đó thu tiền mặt được
        MOCK_QUERY_RESPONSE.set(Map.of(
                "vnp_ResponseCode", "00",
                "vnp_Message", "Unpaid",
                "vnp_TxnRef", txnRef,
                "vnp_Amount", "5500000",
                "vnp_BankCode", "",
                "vnp_PayDate", "",
                "vnp_TransactionNo", "",
                "vnp_TransactionType", "01",
                "vnp_TransactionStatus", "02"));

        send("/api/pos/payments/" + paymentId + "/cancel", cashier, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.orderPaymentStatus").value("FAILED"));

        send("/api/pos/orders/" + orderId + "/payments", cashier,
                Map.of("method", "CASH", "amount", 55_000, "tendered", 60_000, "register", register),
                UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderPaymentStatus").value("PAID"));
    }

    @Test
    void giamGiaTayCanQuyenTrucTiepVaXoaKhoiPhucTongTien() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        assertThat(count("""
                SELECT count(*) FROM employee_roles er JOIN role_permissions rp ON rp.role_id = er.role_id
                WHERE er.employee_id = ? AND rp.permission_code = 'ORDER_DISCOUNT' AND rp.requires_pin
                """, cashierId)).isPositive();

        // Thu ngân chỉ có quyền yêu cầu PIN -> 403.
        send("/api/pos/orders/" + orderId + "/discounts/manual", cashier,
                Map.of("amount", 10_000, "reason", "Khách quen"), null)
                .andExpect(status().isForbidden());

        // Áp giảm giá tay 10.000đ -> tổng còn 45.000đ
        send("/api/pos/orders/" + orderId + "/discounts/manual", managerToken,
                Map.of("amount", 10_000, "reason", "Khách quen"), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(10_000))
                .andExpect(jsonPath("$.total").value(45_000));
        assertThat(count("SELECT count(*) FROM order_discounts WHERE order_id = ? AND approved_by = " + managerId,
                orderId)).isEqualTo(1);

        long discountId = owner.sql("SELECT id FROM order_discounts WHERE order_id = ? AND kind = 'MANUAL'")
                .param(orderId).query(Long.class).single();

        // Không thể xóa nếu chỉ có ORDER_PAYMENT và ORDER_DISCOUNT yêu cầu PIN.
        mvc.perform(delete("/api/pos/orders/" + orderId + "/discounts/manual")
                        .header("Authorization", cashier))
                .andExpect(status().isForbidden());
        assertThat(count("SELECT count(*) FROM order_discounts WHERE id = ?", discountId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM audit_log WHERE module = 'order_discounts' AND action = 'DELETE' AND record_id = ?",
                String.valueOf(discountId))).isZero();

        long discountOnlyRole = fixtures.role(Fixtures.unique("DISCOUNT_ONLY"));
        fixtures.permission(discountOnlyRole, "ORDER_DISCOUNT", false);
        String discountOnlyCode = Fixtures.unique("discount");
        long discountOnlyId = fixtures.employee(discountOnlyCode, discountOnlyCode, PASSWORD, null);
        owner.sql("INSERT INTO employee_roles (employee_id, role_id) VALUES (?, ?)")
                .param(discountOnlyId).param(discountOnlyRole).update();
        mvc.perform(delete("/api/pos/orders/" + orderId + "/discounts/manual")
                        .header("Authorization", fixtures.token(discountOnlyCode, PASSWORD)))
                .andExpect(status().isForbidden());
        assertThat(count("SELECT count(*) FROM order_discounts WHERE id = ?", discountId)).isEqualTo(1);

        // Người có cả hai quyền xóa, tổng trở lại và audit ghi nhận người xóa cùng giá trị cũ.
        mvc.perform(delete("/api/pos/orders/" + orderId + "/discounts/manual")
                        .header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(0))
                .andExpect(jsonPath("$.total").value(55_000));
        assertThat(count("""
                SELECT count(*) FROM audit_log
                WHERE module = 'order_discounts' AND action = 'DELETE' AND record_id = ?
                  AND employee_id = %d AND old_value ->> 'amount' = '10000'
                  AND old_value ->> 'reason' = 'Khách quen' AND new_value IS NULL
                  AND created_at IS NOT NULL
                """.formatted(managerId), String.valueOf(discountId))).isEqualTo(1);
    }

    private static String s(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}

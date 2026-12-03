package com.artisan.cafe;

import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.GatewayEventOutcome;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.model.PaymentGatewayEvent;
import com.artisan.cafe.repository.PaymentGatewayEventRepository;
import com.artisan.cafe.repository.PaymentRefundRepository;
import com.artisan.cafe.support.Fixtures;
import com.artisan.cafe.utils.VnpaySigner;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RefundAndInvoiceTests extends OrderTestBase {

    private static final String TMN = "TESTTMN1";
    private static final String SECRET = "TESTSECRETKEY0123456789ABCDEF0123456789";
    private static final HttpServer MOCK_VNPAY;
    private static final AtomicReference<Map<String, Object>> MOCK_REFUND_RESPONSE = new AtomicReference<>();
    private static final AtomicInteger REFUND_HTTP_CALLS = new AtomicInteger();

    static {
        try {
            MOCK_VNPAY = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            MOCK_VNPAY.createContext("/merchant_webapi/api/transaction", exchange -> {
                REFUND_HTTP_CALLS.incrementAndGet();
                byte[] reqBytes = exchange.getRequestBody().readAllBytes();
                @SuppressWarnings("unchecked")
                Map<String, Object> req = new tools.jackson.databind.json.JsonMapper().readValue(reqBytes, Map.class);
                Map<String, Object> resp = new LinkedHashMap<>(MOCK_REFUND_RESPONSE.get());
                resp.putIfAbsent("vnp_ResponseId", "RES-" + UUID.randomUUID().toString().substring(0, 8));
                resp.putIfAbsent("vnp_Command", req.get("vnp_Command"));
                resp.putIfAbsent("vnp_TmnCode", TMN);
                resp.putIfAbsent("vnp_TxnRef", req.get("vnp_TxnRef"));
                resp.putIfAbsent("vnp_Amount", req.get("vnp_Amount"));
                resp.putIfAbsent("vnp_TransactionType", req.get("vnp_TransactionType"));
                resp.putIfAbsent("vnp_OrderInfo", req.get("vnp_OrderInfo"));
                String data = String.join("|",
                        s(resp.get("vnp_ResponseId")), s(resp.get("vnp_Command")), s(resp.get("vnp_ResponseCode")),
                        s(resp.get("vnp_Message")), s(resp.get("vnp_TmnCode")), s(resp.get("vnp_TxnRef")),
                        s(resp.get("vnp_Amount")), s(resp.get("vnp_BankCode")), s(resp.get("vnp_PayDate")),
                        s(resp.get("vnp_TransactionNo")), s(resp.get("vnp_TransactionType")), s(resp.get("vnp_TransactionStatus")),
                        s(resp.get("vnp_OrderInfo")));
                resp.put("vnp_SecureHash", VnpaySigner.hmacSha512Hex(SECRET, data));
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

    @MockitoSpyBean
    PaymentRefundRepository refundRepoSpy;
    @Autowired
    PaymentGatewayEventRepository gatewayEventRepo;

    private String managerCode;
    private String managerPin;
    private String ownerToken;
    private String managerToken;
    private long managerId;
    private String register;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        managerCode = Fixtures.unique("MGR");
        managerPin = "789012";
        String managerUsername = Fixtures.unique("mgr");
        managerId = fixtures.employee(managerCode, managerUsername, PASSWORD, managerPin, "MANAGER");
        managerToken = fixtures.token(managerUsername, PASSWORD);
        fixtures.employee(Fixtures.unique("OWN"), "chuquan_test", PASSWORD, managerPin, "OWNER");
        ownerToken = fixtures.token("chuquan_test", PASSWORD);
        register = Fixtures.unique("POS");
        fixtures.openCashShift(cashierId, register, 1_000_000);
    }

    @AfterAll
    void stopMock() {
        MOCK_VNPAY.stop(0);
    }

    @Test
    void hoanTienMatMotPhanTruKetCaVaHoanToanBoChuyenRefunded() throws Exception {
        JsonNode order = created(takeaway(line(latteM, 1, pearl), line(teaVariant, 1, sugar70)));
        long orderId = order.get("id").asLong();
        // Latte M + trân châu = 62.000, Trà đào = 45.000 -> tổng 107.000
        long latteItemId = order.get("items").get(0).get("id").asLong();

        // Chưa thu: còn phải thu bằng tổng do máy chủ tính
        mvc.perform(get("/api/pos/orders/" + orderId + "/invoice").header("Authorization", cashier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingAmount").value(107_000));

        JsonNode payment = tree(send("/api/pos/orders/" + orderId + "/payments", cashier,
                Map.of("method", "CASH", "amount", 107_000, "tendered", 110_000, "register", register),
                UUID.randomUUID())
                .andExpect(status().isCreated()));
        long paymentId = payment.get("id").asLong();
        assertThat(count("""
                SELECT count(*) FROM employee_roles er JOIN role_permissions rp ON rp.role_id = er.role_id
                WHERE er.employee_id = ? AND rp.permission_code = 'ORDER_REFUND' AND rp.requires_pin
                """, cashierId)).isPositive();

        // Hoàn 1 món (62.000đ) -> trừ két ca hiện tại, đơn vẫn PAID
        send("/api/pos/payments/" + paymentId + "/refunds", cashier,
                refundBody(62_000, latteItemId, "Pha nhầm sữa", "CASH", null, register),
                UUID.randomUUID()).andExpect(status().isForbidden());
        send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                refundBody(62_000, latteItemId, "Pha nhầm sữa", "CASH", null, register),
                UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(62_000))
                .andExpect(jsonPath("$.orderItemId").value(latteItemId));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");
        assertThat(count("SELECT count(*) FROM payment_refunds WHERE payment_id = ? AND approved_by = " + managerId,
                paymentId)).isEqualTo(1);

        // Kiểm tra két ca hiện tại đã trừ 62.000đ
        mvc.perform(get("/api/pos/cash-shifts/current").param("register", register)
                        .header("Authorization", cashier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cashRefunds").value(62_000));

        // Hoàn nốt 45.000đ -> payment & order thành REFUNDED
        send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                refundBody(45_000, null, "Khách đổi ý", "CASH", null, register),
                UUID.randomUUID())
                .andExpect(status().isCreated());
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("REFUNDED");

        // Kiểm tra hóa đơn có đủ món, thanh toán và hoàn
        mvc.perform(get("/api/pos/orders/" + orderId + "/invoice").header("Authorization", cashier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(107_000))
                .andExpect(jsonPath("$.paidTotal").value(107_000))
                .andExpect(jsonPath("$.refundedTotal").value(107_000))
                .andExpect(jsonPath("$.netPaidTotal").value(0))
                // Đã thu đủ rồi hoàn: hoàn tiền không làm phát sinh khoản phải thu mới
                .andExpect(jsonPath("$.remainingAmount").value(0))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.payments[0].refunds.length()").value(2));

        String orderCode = orderValue(orderId, "code");
        mvc.perform(get("/api/pos/invoices").param("q", orderCode).header("Authorization", cashier))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].orderCode").value(orderCode));
    }

    @Test
    void haiYeuCauHoanSongSongKhongVuotSoDaThu() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        long paymentId = tree(send("/api/pos/orders/" + orderId + "/payments", cashier,
                Map.of("method", "CARD", "amount", 55_000), UUID.randomUUID())
                .andExpect(status().isCreated())).get("id").asLong();

        String t1 = UUID.randomUUID().toString();
        String t2 = UUID.randomUUID().toString();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (String token : List.of(t1, t2)) {
                Callable<Integer> task = () -> {
                    ready.countDown();
                    start.await();
                    return send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                            refundBody(40_000, null, "Hoàn song song", "CARD", token, null),
                            UUID.randomUUID())
                            .andReturn().getResponse().getStatus();
                };
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();
            for (Future<Integer> f : futures) {
                statuses.add(f.get());
            }
        }
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM payment_refunds WHERE payment_id = ?", paymentId))
                .isEqualTo(40_000);
    }

    @Test
    void hoanVnpayThanhCongTuChoiVaLoiGhiPhieuCanXuLyKhongGoiLaiLanHai() throws Exception {
        // Tạo và thanh toán đơn qua VNPAY
        long orderId = createdId(takeaway(line(latteM, 1)));
        JsonNode created = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        long paymentId = created.get("paymentId").asLong();
        String txnRef = created.get("txnRef").asString();
        owner.sql("UPDATE payments SET status = 'PAID', external_ref = ? WHERE id = ?")
                .param("VNP-RF-" + txnRef).param(paymentId).update();

        // 1. Cổng từ chối -> không ghi payment_refunds, ghi sự kiện REJECTED
        REFUND_HTTP_CALLS.set(0);
        MOCK_REFUND_RESPONSE.set(Map.of(
                "vnp_ResponseCode", "99",
                "vnp_Message", "Rejected",
                "vnp_BankCode", "NCB",
                "vnp_PayDate", "20261201233000",
                "vnp_TransactionNo", "14000999",
                "vnp_TransactionStatus", "02"));

        String tokenReject = UUID.randomUUID().toString();
        send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                refundBody(55_000, null, "Hoàn thử thất bại", "BANK_QR", tokenReject, null),
                UUID.randomUUID())
                .andExpect(status().isBadGateway());
        assertThat(count("SELECT count(*) FROM payment_refunds WHERE payment_id = ?", paymentId)).isZero();
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE payment_id = ? AND kind = 'REFUND' AND outcome = 'REJECTED'", paymentId))
                .isEqualTo(1);

        // 2. Cổng chấp nhận nhưng ghi phiếu lỗi -> NEEDS_REVIEW, hiện trong /api/admin/payments/review, chặn gọi lần hai
        REFUND_HTTP_CALLS.set(0);
        MOCK_REFUND_RESPONSE.set(Map.of(
                "vnp_ResponseCode", "00",
                "vnp_Message", "Success",
                "vnp_BankCode", "NCB",
                "vnp_PayDate", "20261201233100",
                "vnp_TransactionNo", "14001000",
                "vnp_TransactionStatus", "00"));
        try {
            doThrow(new DataRetrievalFailureException("Simulated DB write failure"))
                    .when(refundRepoSpy).saveAndFlush(any());
            String tokenFailDb = UUID.randomUUID().toString();
            send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                    refundBody(55_000, null, "Hoàn lỗi ghi DB", "BANK_QR", tokenFailDb, null),
                    UUID.randomUUID())
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(refundRepoSpy);
        }
        assertThat(REFUND_HTTP_CALLS.get()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM payment_refunds WHERE payment_id = ?", paymentId)).isZero();

        // Xuất hiện trong danh sách cần xử lý
        mvc.perform(get("/api/admin/payments/review").header("Authorization", ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.paymentId==" + paymentId + ")].outcome")
                        .value(org.hamcrest.Matchers.hasItem("NEEDS_REVIEW")));

        // Lần gọi thứ hai bị chặn trước khi gọi VNPAY (số lần gọi HTTP vẫn là 1)
        String tokenSecond = UUID.randomUUID().toString();
        send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                refundBody(55_000, null, "Hoàn lần hai", "BANK_QR", tokenSecond, null),
                UUID.randomUUID())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_IN_PROGRESS"));
        assertThat(REFUND_HTTP_CALLS.get()).isEqualTo(1);

        // 3. Giao dịch VNPAY sạch khác hoàn thành công -> payment_refunds được ghi, outcome = APPLIED
        long order2 = createdId(takeaway(line(latteM, 1)));
        JsonNode p2 = tree(send("/api/pos/orders/" + order2 + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        long pay2 = p2.get("paymentId").asLong();
        String txn2 = p2.get("txnRef").asString();
        owner.sql("UPDATE payments SET status = 'PAID', external_ref = ? WHERE id = ?")
                .param("VNP-RF2-" + txn2).param(pay2).update();

        String tokenOk = UUID.randomUUID().toString();
        send("/api/pos/payments/" + pay2 + "/refunds", managerToken,
                refundBody(55_000, null, "Hoàn VNPAY thành công", "BANK_QR", tokenOk, null),
                UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(55_000));
        assertThat(orderValue(order2, "payment_status")).isEqualTo("REFUNDED");
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE payment_id = ? AND kind = 'REFUND' AND outcome = 'APPLIED'", pay2))
                .isEqualTo(1);
    }

    private String issueRefundApproval(long paymentId) throws Exception {
        JsonNode res = tree(send("/api/pos/approvals", cashier,
                Map.of("employeeCode", managerCode, "pin", managerPin,
                        "permission", "ORDER_REFUND", "target", "payment:" + paymentId), null)
                .andExpect(status().isOk()));
        return res.get("approvalToken").asString();
    }

    private static Map<String, Object> refundBody(long amount, Long orderItemId, String reason,
                                                  String method, String approvalToken, String register) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amount);
        if (orderItemId != null) {
            body.put("orderItemId", orderItemId);
        }
        body.put("reason", reason);
        body.put("method", method);
        body.put("approvalToken", approvalToken);
        if (register != null) {
            body.put("register", register);
        }
        return body;
    }

    private static String s(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}

package com.artisan.cafe;

import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.configuration.VnpayTrustSignedReturnWarning;
import com.artisan.cafe.service.GatewayResultService;
import com.artisan.cafe.service.PaymentGateway.GatewayQueryResult;
import com.artisan.cafe.service.impl.ExpireOrdersJob;
import com.artisan.cafe.service.impl.ExpirePaymentsJob;
import com.artisan.cafe.support.Fixtures;
import com.artisan.cafe.utils.VnpaySigner;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(OutputCaptureExtension.class)
class VnpayIpnTests extends OrderTestBase {

    private static final String TMN = "TESTTMN1";
    private static final String SECRET = "TESTSECRETKEY0123456789ABCDEF0123456789";
    private static final HttpServer MOCK_VNPAY;
    private static final AtomicReference<Map<String, Object>> MOCK_QUERY_RESPONSE = new AtomicReference<>();
    private static final AtomicInteger QUERY_CALLS = new AtomicInteger();
    private static final AtomicInteger QUERY_HTTP_STATUS = new AtomicInteger(200);

    static {
        try {
            MOCK_VNPAY = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            MOCK_VNPAY.createContext("/merchant_webapi/api/transaction", exchange -> {
                QUERY_CALLS.incrementAndGet();
                if (QUERY_HTTP_STATUS.get() != 200) {
                    exchange.getRequestBody().readAllBytes();
                    exchange.sendResponseHeaders(502, -1);
                    exchange.close();
                    return;
                }
                byte[] reqBytes = exchange.getRequestBody().readAllBytes();
                @SuppressWarnings("unchecked")
                Map<String, Object> req = new tools.jackson.databind.json.JsonMapper().readValue(reqBytes, Map.class);
                Map<String, Object> template = MOCK_QUERY_RESPONSE.get();
                Map<String, Object> resp = new LinkedHashMap<>();
                if (template != null) {
                    resp.putAll(template);
                }
                resp.putIfAbsent("vnp_ResponseId", "RES-" + UUID.randomUUID().toString().substring(0, 8));
                resp.putIfAbsent("vnp_Command", req.get("vnp_Command"));
                resp.putIfAbsent("vnp_TmnCode", TMN);
                resp.putIfAbsent("vnp_TxnRef", req.get("vnp_TxnRef"));
                resp.putIfAbsent("vnp_OrderInfo", req.get("vnp_OrderInfo"));
                resp.putIfAbsent("vnp_PromotionCode", "");
                resp.putIfAbsent("vnp_PromotionAmount", "");
                if (!resp.containsKey("vnp_SecureHash")) {
                    resp.put("vnp_SecureHash", signQueryResp(resp));
                }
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
    static void vnpayProperties(DynamicPropertyRegistry r) {
        r.add("app.vnpay.tmn-code", () -> TMN);
        r.add("app.vnpay.hash-secret", () -> SECRET);
        r.add("app.vnpay.api-url", () -> "http://127.0.0.1:" + MOCK_VNPAY.getAddress().getPort()
                + "/merchant_webapi/api/transaction");
    }

    @Autowired
    AppProperties props;
    @Autowired
    ExpirePaymentsJob expirePaymentsJob;
    @Autowired
    ExpireOrdersJob expireOrdersJob;
    @Autowired
    GatewayResultService gatewayResults;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
    }

    @AfterAll
    void stopMock() {
        MOCK_VNPAY.stop(0);
    }

    @Test
    void taoUrlCoChuKyHan15PhutVaChongHuyDonWebDangChoThanhToan() throws Exception {
        // Tạo đơn web công khai
        Map<String, Object> webBody = new LinkedHashMap<>();
        webBody.put("channel", "TAKEAWAY");
        webBody.put("guestName", "Khách web");
        webBody.put("guestPhone", "0900000001");
        webBody.put("items", List.of(line(latteM, 1)));
        JsonNode webOrder = tree(send("/api/public/orders", null, webBody, UUID.randomUUID())
                .andExpect(status().isCreated()));
        String guestToken = webOrder.get("guestToken").asString();

        JsonNode created = tree(send("/api/public/orders/" + guestToken + "/vnpay", null, null, UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(55_000))
                .andExpect(jsonPath("$.txnRef").isNotEmpty())
                .andExpect(jsonPath("$.paymentUrl").isNotEmpty()));
        long orderId = created.get("orderId").asLong();

        String url = created.get("paymentUrl").asString();
        Map<String, String> query = parseQuery(url);
        assertThat(query.get("vnp_Amount")).isEqualTo("5500000");
        assertThat(query.get("vnp_TmnCode")).isEqualTo(TMN);
        assertThat(VnpaySigner.verifyParams(query, SECRET)).isTrue();
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");

        // Đơn web đang có giao dịch VNPAY PENDING không bị ExpireOrdersJob hủy
        expireOrdersJob.expireOlderThan(OffsetDateTime.now().plusHours(1), 30);
        assertThat(orderValue(orderId, "status")).isEqualTo("PENDING");
    }

    @Test
    void ipnHopLeLapSaiChuKySaiTienKhongCoMaVaGui10LanSongSong() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        JsonNode created = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        String txnRef = created.get("txnRef").asString();

        // Sai chữ ký -> 97, lưu gateway event REJECTED
        Map<String, String> badSig = ipnParams(txnRef, 55_000, "00", "00", "VNP-BAD");
        badSig.put("vnp_SecureHash", "deadbeef".repeat(16));
        performIpn(badSig)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("97"));
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND outcome = 'REJECTED' AND NOT signature_valid", txnRef))
                .isEqualTo(1);
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");

        // Không có mã giao dịch -> 01
        performIpn(signedIpnParams("UNKNOWN-" + UUID.randomUUID(), 55_000, "00", "00", "VNP-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("01"));

        // Lệch số tiền -> 04
        performIpn(signedIpnParams(txnRef, 50_000, "00", "00", "VNP-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("04"));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");

        // 10 IPN hợp lệ gửi song song (SC-001): đúng 1 cái APPLIED (00), 9 cái DUPLICATE (02)
        Map<String, String> valid = signedIpnParams(txnRef, 55_000, "00", "00", "VNP-" + txnRef);
        int threads = 10;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(threads)) {
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<String> task = () -> {
                    ready.countDown();
                    start.await();
                    MvcResult res = performIpn(valid).andExpect(status().isOk()).andReturn();
                    return json.readTree(res.getResponse().getContentAsString()).get("RspCode").asString();
                };
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();
            List<String> codes = new ArrayList<>();
            for (Future<String> f : futures) {
                codes.add(f.get());
            }
            assertThat(codes.stream().filter("00"::equals).count()).isEqualTo(1);
            assertThat(codes.stream().filter("02"::equals).count()).isEqualTo(9);
        }

        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND outcome = 'APPLIED'", txnRef)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND outcome = 'DUPLICATE'", txnRef)).isEqualTo(9);

        // IPN lặp tiếp theo -> 02
        performIpn(valid)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("02"));
    }

    @Test
    void trangTraVeGoiTraCuuVaQuaHanMoiTraCuuTruocKhiDanhDauThatBai() throws Exception {
        // Return URL kiểm tra chữ ký và gọi querydr trước khi ghi nhận PAID
        long order1 = createdId(takeaway(line(latteM, 1)));
        String txn1 = tree(send("/api/pos/orders/" + order1 + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("txnRef").asString();

        MOCK_QUERY_RESPONSE.set(Map.of(
                "vnp_ResponseCode", "00",
                "vnp_Message", "Success",
                "vnp_TxnRef", txn1,
                "vnp_Amount", "5500000",
                "vnp_BankCode", "NCB",
                "vnp_PayDate", "20261201232000",
                "vnp_TransactionNo", "VNP-RET-" + txn1,
                "vnp_TransactionType", "01",
                "vnp_TransactionStatus", "00"));

        Map<String, String> retParams = signedIpnParams(txn1, 55_000, "00", "00", "VNP-RET-" + txn1);
        var req = get("/api/public/vnpay/return");
        for (var e : retParams.entrySet()) {
            req = req.param(e.getKey(), e.getValue());
        }
        mvc.perform(req)
                .andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PAID")));
        assertThat(orderValue(order1, "payment_status")).isEqualTo("PAID");

        // Quá hạn: querydr trả chưa thanh toán (vnp_TransactionStatus = 02) -> FAILED
        long order2 = createdId(takeaway(line(latteM, 1)));
        JsonNode p2 = tree(send("/api/pos/orders/" + order2 + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        long pay2 = p2.get("paymentId").asLong();
        String txn2 = p2.get("txnRef").asString();
        owner.sql("UPDATE payments SET expires_at = now() - interval '5 minutes' WHERE id = ?").param(pay2).update();

        MOCK_QUERY_RESPONSE.set(Map.of(
                "vnp_ResponseCode", "00",
                "vnp_Message", "Unpaid",
                "vnp_TxnRef", txn2,
                "vnp_Amount", "5500000",
                "vnp_BankCode", "",
                "vnp_PayDate", "",
                "vnp_TransactionNo", "",
                "vnp_TransactionType", "01",
                "vnp_TransactionStatus", "02"));

        int processed = expirePaymentsJob.expireOlderThan(OffsetDateTime.now());
        assertThat(processed).isGreaterThanOrEqualTo(1);
        assertThat(orderValue(order2, "payment_status")).isEqualTo("FAILED");
    }

    @Test
    void thanhCongDenMuonDonChuaThuGhiNhanPaidVaDonDaHuyHoacDaThuGhiNeedsReview() throws Exception {
        // Trường hợp 1: đến muộn (đã FAILED), đơn chưa thu cách khác -> PAID
        long order1 = createdId(takeaway(line(latteM, 1)));
        JsonNode p1 = tree(send("/api/pos/orders/" + order1 + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        String txn1 = p1.get("txnRef").asString();
        owner.sql("UPDATE payments SET status = 'FAILED' WHERE id = ?").param(p1.get("paymentId").asLong()).update();

        performIpn(signedIpnParams(txn1, 55_000, "00", "00", "VNP-LATE-1-" + txn1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"));
        assertThat(orderValue(order1, "payment_status")).isEqualTo("PAID");

        // Trường hợp 2: đến muộn nhưng đơn đã hủy -> NEEDS_REVIEW + vẫn trả 00 cho cổng
        long order2 = createdId(takeaway(line(latteM, 1)));
        JsonNode p2 = tree(send("/api/pos/orders/" + order2 + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        String txn2 = p2.get("txnRef").asString();
        owner.sql("UPDATE payments SET status = 'FAILED' WHERE id = ?").param(p2.get("paymentId").asLong()).update();
        owner.sql("UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Khách hủy' WHERE id = ?").param(order2).update();

        performIpn(signedIpnParams(txn2, 55_000, "00", "00", "VNP-LATE-2-" + txn2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"));
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND outcome = 'NEEDS_REVIEW'", txn2))
                .isEqualTo(1);

        // Trường hợp 3: đến muộn nhưng đơn đã thu bằng tiền khác -> NEEDS_REVIEW
        long order3 = createdId(takeaway(line(latteM, 1)));
        JsonNode p3 = tree(send("/api/pos/orders/" + order3 + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        String txn3 = p3.get("txnRef").asString();
        owner.sql("UPDATE payments SET status = 'FAILED' WHERE id = ?").param(p3.get("paymentId").asLong()).update();
        pay(order3);

        performIpn(signedIpnParams(txn3, 55_000, "00", "00", "VNP-LATE-3-" + txn3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"));
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND outcome = 'NEEDS_REVIEW'", txn3))
                .isEqualTo(1);
    }

    @Test
    void chuaCauHinhKhoaTra409VnpayNotConfigured() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        String savedTmn = props.getVnpay().getTmnCode();
        try {
            props.getVnpay().setTmnCode("");
            send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("VNPAY_NOT_CONFIGURED"));
        } finally {
            props.getVnpay().setTmnCode(savedTmn);
        }
    }

    @Test
    void query99KhongChoTaoLaiVaIpnMoHoKhongDanhDauThatBai() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("txnRef").asString();
        MOCK_QUERY_RESPONSE.set(Map.of("vnp_ResponseCode", "99", "vnp_Message", "Unexpected error"));
        send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("chưa xác định được kết quả")));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        for (String code : List.of("07", "99", "XY")) {
            performIpn(signedIpnParams(txn, 55_000, code, code, "VNP-" + code))
                    .andExpect(jsonPath("$.RspCode").value("00"));
        }
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'IPN' AND outcome = 'NEEDS_REVIEW'", txn))
                .isEqualTo(3);
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        performIpn(signedIpnParams(txn, 55_000, "24", "02", "VNP-24"))
                .andExpect(jsonPath("$.RspCode").value("00"));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("FAILED");
    }

    @Test
    void returnThatBaiDaKyKhongQueryChoPhepThuLaiVaTuChoiChuKySai() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        JsonNode created = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        String txn = created.get("txnRef").asString();
        Map<String, String> callback = signedIpnParams(txn, 55_000, "24", "02", "VNP-CANCEL");
        Map<String, String> bad = new LinkedHashMap<>(callback);
        bad.put("vnp_SecureHash", "0".repeat(128));
        performReturn(bad).andExpect(header().string("Location",
                org.hamcrest.Matchers.containsString("status=INVALID_SIGNATURE")));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN' AND outcome = 'REJECTED'", txn))
                .isEqualTo(1);
        performReturn(signedIpnParams(txn, 54_000, "24", "02", "VNP-WRONG-AMOUNT"))
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=REJECTED")));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        int before = QUERY_CALLS.get();
        performReturn(callback).andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=FAILED")));
        performReturn(callback).andExpect(status().isFound());
        assertThat(QUERY_CALLS.get()).isEqualTo(before);
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN' AND outcome = 'DUPLICATE'", txn))
                .isEqualTo(1);
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("FAILED");
        JsonNode retry = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.amount").value(55_000)));
        assertThat(retry.get("txnRef").asString()).isNotEqualTo(txn);
        String paidTxn = retry.get("txnRef").asString();
        performIpn(signedIpnParams(paidTxn, 55_000, "00", "00", "VNP-PAID"))
                .andExpect(jsonPath("$.RspCode").value("00"));
        performReturn(signedIpnParams(paidTxn, 55_000, "24", "02", "VNP-LATE-CANCEL"))
                .andExpect(status().isFound());
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN' AND outcome = 'DUPLICATE'", paidTxn))
                .isEqualTo(1);
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");
    }

    @Test
    void returnThanhCongNhungQueryLoiHoacMoHoChuyenVePending() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("txnRef").asString();
        Map<String, String> callback = signedIpnParams(txn, 55_000, "00", "00", "VNP-OK");
        MOCK_QUERY_RESPONSE.set(Map.of("vnp_ResponseCode", "99", "vnp_Message", "Unexpected error"));
        performReturn(callback).andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PENDING")));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        QUERY_HTTP_STATUS.set(502);
        try {
            performReturn(callback).andExpect(status().isFound())
                    .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PENDING")));
        } finally {
            QUERY_HTTP_STATUS.set(200);
        }
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN' AND response_code = 'QUERY_ERROR' AND outcome = 'NEEDS_REVIEW'", txn))
                .isEqualTo(1);
        MOCK_QUERY_RESPONSE.set(Map.of("vnp_ResponseCode", "00", "vnp_Message", "Unknown",
                "vnp_Amount", "5500000", "vnp_TransactionStatus", "07"));
        performReturn(callback).andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PENDING")));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
    }

    @Test
    void trustedReturnQueryLoiGhiPaidMotLanVaIpnDenSauLaDuplicate() throws Exception {
        boolean previous = props.getVnpay().isTrustSignedReturn();
        props.getVnpay().setTrustSignedReturn(true);
        try {
            long orderId = createdId(takeaway(line(latteM, 1)));
            String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                    .andExpect(status().isCreated())).get("txnRef").asString();
            Map<String, String> callback = signedIpnParams(txn, 55_000, "00", "00", "VNP-TRUST");
            QUERY_HTTP_STATUS.set(502);
            performReturn(callback).andExpect(header().string("Location",
                    org.hamcrest.Matchers.containsString("status=PAID")));
            performReturn(callback).andExpect(header().string("Location",
                    org.hamcrest.Matchers.containsString("status=PAID")));
            QUERY_HTTP_STATUS.set(200);
            performIpn(callback).andExpect(jsonPath("$.RspCode").value("02"));
            assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");
            assertThat(count("SELECT coalesce(sum(amount), 0) FROM payments WHERE order_id = ? AND status = 'PAID'",
                    orderId)).isEqualTo(55_000);
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN'
                      AND outcome = 'APPLIED' AND payload ->> 'trustedSignedReturn' = 'true'
                    """, txn)).isEqualTo(1);
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN'
                      AND outcome = 'DUPLICATE' AND payload ->> 'trustedSignedReturn' = 'true'
                    """, txn)).isEqualTo(1);
        } finally {
            QUERY_HTTP_STATUS.set(200);
            props.getVnpay().setTrustSignedReturn(previous);
        }
    }

    @Test
    void trustedReturnQuery99KhongKyVaTuChoiSaiChuKySaiTienMa07() throws Exception {
        boolean previous = props.getVnpay().isTrustSignedReturn();
        props.getVnpay().setTrustSignedReturn(true);
        try {
            long orderId = createdId(takeaway(line(latteM, 1)));
            String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                    .andExpect(status().isCreated())).get("txnRef").asString();
            Map<String, String> callback = signedIpnParams(txn, 55_000, "00", "00", "VNP-TRUST-99");
            Map<String, String> bad = new LinkedHashMap<>(callback);
            bad.put("vnp_SecureHash", "0".repeat(128));
            performReturn(bad).andExpect(header().string("Location",
                    org.hamcrest.Matchers.containsString("status=INVALID_SIGNATURE")));
            MOCK_QUERY_RESPONSE.set(Map.of("vnp_ResponseCode", "99", "vnp_Message", "Unexpected error",
                    "vnp_SecureHash", ""));
            performReturn(signedIpnParams(txn, 54_000, "00", "00", "VNP-WRONG"))
                    .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=REJECTED")));
            assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
            performReturn(signedIpnParams(txn, 55_000, "07", "07", "VNP-07"))
                    .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PENDING")));
            assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
            performReturn(callback).andExpect(header().string("Location",
                    org.hamcrest.Matchers.containsString("status=PAID")));
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN'
                      AND outcome = 'REJECTED'
                    """, txn)).isEqualTo(3);
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN'
                      AND outcome = 'APPLIED' AND payload ->> 'trustedSignedReturn' = 'true'
                    """, txn)).isEqualTo(1);
        } finally {
            props.getVnpay().setTrustSignedReturn(previous);
        }
    }

    @Test
    void trustedReturnTonTrongQuery91VaThanhCongDenMuonCanReview() throws Exception {
        boolean previous = props.getVnpay().isTrustSignedReturn();
        props.getVnpay().setTrustSignedReturn(true);
        try {
            long pendingOrder = createdId(takeaway(line(latteM, 1)));
            String pendingTxn = tree(send("/api/pos/orders/" + pendingOrder + "/vnpay",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated())).get("txnRef").asString();
            MOCK_QUERY_RESPONSE.set(Map.of("vnp_ResponseCode", "91", "vnp_Message", "Not found"));
            performReturn(signedIpnParams(pendingTxn, 55_000, "00", "00", "VNP-91"))
                    .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=FAILED")));
            assertThat(orderValue(pendingOrder, "payment_status")).isEqualTo("FAILED");
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ?
                      AND payload ->> 'trustedSignedReturn' = 'true'
                    """, pendingTxn)).isZero();

            QUERY_HTTP_STATUS.set(502);
            long lateOrder = createdId(takeaway(line(latteM, 1)));
            JsonNode lateCreated = tree(send("/api/pos/orders/" + lateOrder + "/vnpay",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated()));
            owner.sql("UPDATE payments SET status = 'FAILED' WHERE id = ?")
                    .param(lateCreated.get("paymentId").asLong()).update();
            performReturn(signedIpnParams(lateCreated.get("txnRef").asString(), 55_000,
                    "00", "00", "VNP-LATE-PAID"))
                    .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PAID")));
            assertThat(orderValue(lateOrder, "payment_status")).isEqualTo("PAID");
            for (boolean cancelled : List.of(true, false)) {
                long orderId = createdId(takeaway(line(latteM, 1)));
                JsonNode created = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                        cashier, null, UUID.randomUUID()).andExpect(status().isCreated()));
                String txn = created.get("txnRef").asString();
                owner.sql("UPDATE payments SET status = 'FAILED' WHERE id = ?")
                        .param(created.get("paymentId").asLong()).update();
                if (cancelled) {
                    owner.sql("UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Khách hủy' WHERE id = ?")
                            .param(orderId).update();
                } else {
                    pay(orderId);
                }
                performReturn(signedIpnParams(txn, 55_000, "00", "00", "VNP-LATE"))
                        .andExpect(header().string("Location",
                                org.hamcrest.Matchers.containsString("status=NEEDS_REVIEW")));
                assertThat(count("""
                        SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN'
                          AND outcome = 'NEEDS_REVIEW' AND payload ->> 'trustedSignedReturn' = 'true'
                        """, txn)).isEqualTo(1);
                assertThat(count("SELECT coalesce(sum(amount), 0) FROM payments WHERE order_id = ? AND status = 'PAID'",
                        orderId)).isEqualTo(cancelled ? 0 : 55_000);
            }
        } finally {
            QUERY_HTTP_STATUS.set(200);
            props.getVnpay().setTrustSignedReturn(previous);
        }
    }

    @Test
    void trustedReturnTonTrongQueryCoChuKyBaoDaoGiaoDichHoacNghiGianLan() throws Exception {
        boolean previous = props.getVnpay().isTrustSignedReturn();
        props.getVnpay().setTrustSignedReturn(true);
        try {
            for (String statusCode : List.of("04", "07")) {
                long orderId = createdId(takeaway(line(latteM, 1)));
                String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                        cashier, null, UUID.randomUUID()).andExpect(status().isCreated()))
                        .get("txnRef").asString();
                setQueryStatus(statusCode, txn);
                performReturn(signedIpnParams(txn, 55_000, "00", "00", "VNP-CALLBACK-OK"))
                        .andExpect(header().string("Location",
                                org.hamcrest.Matchers.containsString("status=PENDING")));
                assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
                assertThat(count("""
                        SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN'
                          AND outcome = 'NEEDS_REVIEW' AND signature_valid
                          AND payload ->> 'vnp_TransactionStatus' = ?
                        """, txn, statusCode)).isEqualTo(1);
                assertThat(count("""
                        SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ?
                          AND payload ->> 'trustedSignedReturn' = 'true'
                        """, txn)).isZero();
            }
        } finally {
            props.getVnpay().setTrustSignedReturn(previous);
        }
    }

    @Test
    void trustedReturnVaIpnDongThoiChiThuMotLanKhongDeadlock() throws Exception {
        boolean previous = props.getVnpay().isTrustSignedReturn();
        props.getVnpay().setTrustSignedReturn(true);
        QUERY_HTTP_STATUS.set(502);
        try {
            long orderId = createdId(takeaway(line(latteM, 1)));
            String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated()))
                    .get("txnRef").asString();
            Map<String, String> callback = signedIpnParams(txn, 55_000, "00", "00", "VNP-RACE");
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            try (var pool = Executors.newFixedThreadPool(2)) {
                Future<?> returned = pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    performReturn(callback).andExpect(status().isFound())
                            .andExpect(header().string("Location",
                                    org.hamcrest.Matchers.containsString("status=PAID")));
                    return null;
                });
                Future<?> ipn = pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    performIpn(callback).andExpect(status().isOk());
                    return null;
                });
                assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
                start.countDown();
                returned.get(20, TimeUnit.SECONDS);
                ipn.get(20, TimeUnit.SECONDS);
            }
            assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");
            assertThat(count("SELECT coalesce(sum(amount), 0) FROM payments WHERE order_id = ? AND status = 'PAID'",
                    orderId)).isEqualTo(55_000);
            assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND outcome = 'APPLIED'",
                    txn)).isEqualTo(1);
            assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND outcome = 'DUPLICATE'",
                    txn)).isEqualTo(1);
        } finally {
            QUERY_HTTP_STATUS.set(200);
            props.getVnpay().setTrustSignedReturn(previous);
        }
    }

    @Test
    void trustedReturnChiNhanCallback00Va00ConCoTatKhongTinQuery99KhongKy() throws Exception {
        boolean previous = props.getVnpay().isTrustSignedReturn();
        MOCK_QUERY_RESPONSE.set(Map.of("vnp_ResponseCode", "99", "vnp_Message", "Unexpected error",
                "vnp_SecureHash", ""));
        try {
            props.getVnpay().setTrustSignedReturn(true);
            for (String[] codes : List.of(new String[]{"00", "07"}, new String[]{"07", "00"})) {
                long orderId = createdId(takeaway(line(latteM, 1)));
                String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                        cashier, null, UUID.randomUUID()).andExpect(status().isCreated()))
                        .get("txnRef").asString();
                performReturn(signedIpnParams(txn, 55_000, codes[0], codes[1], "VNP-MIXED"))
                        .andExpect(header().string("Location",
                                org.hamcrest.Matchers.containsString("status=PENDING")));
                assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
                assertThat(count("""
                        SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ?
                          AND outcome = 'APPLIED' AND payload ->> 'trustedSignedReturn' = 'true'
                        """, txn)).isZero();
            }
            props.getVnpay().setTrustSignedReturn(false);
            long orderId = createdId(takeaway(line(latteM, 1)));
            String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated()))
                    .get("txnRef").asString();
            performReturn(signedIpnParams(txn, 55_000, "00", "00", "VNP-FLAG-OFF"))
                    .andExpect(header().string("Location",
                            org.hamcrest.Matchers.containsString("status=PENDING")));
            assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN'
                      AND outcome = 'REJECTED' AND NOT signature_valid AND response_code = '99'
                    """, txn)).isEqualTo(1);
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ?
                      AND outcome = 'APPLIED' AND payload ->> 'trustedSignedReturn' = 'true'
                    """, txn)).isZero();
        } finally {
            props.getVnpay().setTrustSignedReturn(previous);
        }
    }

    @Test
    void canhBaoChiKhiBatVaTrustedReturnKhongLoSecretHayChuKyTrongLog(CapturedOutput output) throws Exception {
        AppProperties local = new AppProperties();
        local.getVnpay().setHashSecret(SECRET);
        local.getVnpay().setTrustSignedReturn(false);
        VnpayTrustSignedReturnWarning warning = new VnpayTrustSignedReturnWarning(local);
        int before = output.getAll().length();
        warning.warnIfEnabled();
        assertThat(output.getAll().substring(before)).doesNotContain("VNPAY_TRUST_SIGNED_RETURN đang bật");
        local.getVnpay().setTrustSignedReturn(true);
        before = output.getAll().length();
        warning.warnIfEnabled();
        assertThat(output.getAll().substring(before))
                .contains("WARN", "VNPAY_TRUST_SIGNED_RETURN đang bật")
                .doesNotContain(SECRET);

        boolean previous = props.getVnpay().isTrustSignedReturn();
        props.getVnpay().setTrustSignedReturn(true);
        QUERY_HTTP_STATUS.set(502);
        try {
            long orderId = createdId(takeaway(line(latteM, 1)));
            String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated()))
                    .get("txnRef").asString();
            Map<String, String> callback = signedIpnParams(txn, 55_000, "00", "00", "VNP-NO-LOG");
            before = output.getAll().length();
            performReturn(callback).andExpect(header().string("Location",
                    org.hamcrest.Matchers.containsString("status=PAID")));
            assertThat(output.getAll().substring(before))
                    .doesNotContain(SECRET, callback.get("vnp_SecureHash"));
        } finally {
            QUERY_HTTP_STATUS.set(200);
            props.getVnpay().setTrustSignedReturn(previous);
        }
    }

    @Test
    void queryVnpay01ChoHuyCon04Va07KhongChoTaoLai() throws Exception {
        long cancellableOrder = createdId(takeaway(line(latteM, 1)));
        JsonNode cancellable = tree(send("/api/pos/orders/" + cancellableOrder + "/vnpay",
                cashier, null, UUID.randomUUID()).andExpect(status().isCreated()));
        setQueryStatus("01", cancellable.get("txnRef").asString());
        send("/api/pos/payments/" + cancellable.get("paymentId").asLong() + "/cancel", cashier, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));
        assertThat(orderValue(cancellableOrder, "payment_status")).isEqualTo("FAILED");

        for (String ambiguousStatus : List.of("04", "07")) {
            long orderId = createdId(takeaway(line(latteM, 1)));
            JsonNode pending = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated()));
            setQueryStatus(ambiguousStatus, pending.get("txnRef").asString());
            send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"))
                    .andExpect(jsonPath("$.message").value(
                            org.hamcrest.Matchers.containsString("chưa xác định được kết quả")));
            assertThat(count("SELECT count(*) FROM payments WHERE id = ? AND status = 'PENDING'",
                    pending.get("paymentId").asLong())).isEqualTo(1);
            assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'QUERY' AND outcome = 'NEEDS_REVIEW'",
                    pending.get("txnRef").asString())).isEqualTo(1);
        }
    }

    @Test
    void quaHanKetQuaMoHoGhiReviewMotLanMoiTrangThai() throws Exception {
        String username = Fixtures.unique("reviewer");
        fixtures.employee(Fixtures.unique("OWN"), username, PASSWORD, null, "OWNER");
        String ownerToken = fixtures.token(username, PASSWORD);
        long orderId = createdId(takeaway(line(latteM, 1)));
        JsonNode created = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        long paymentId = created.get("paymentId").asLong();
        String txn = created.get("txnRef").asString();
        for (String txnStatus : List.of("04", "07")) {
            GatewayQueryResult result = new GatewayQueryResult(true, txn, 55_000, "00", txnStatus,
                    null, false, false, Map.of("vnp_TransactionStatus", txnStatus));
            assertThat(gatewayResults.applyExpiryQuery(paymentId, result)).isFalse();
            assertThat(gatewayResults.applyExpiryQuery(paymentId, result)).isFalse();
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events
                    WHERE payment_id = ? AND kind = 'QUERY' AND outcome = 'NEEDS_REVIEW'
                      AND response_code = '00' AND payload ->> '_queryTransactionStatus' = ?
                    """, paymentId, txnStatus)).isEqualTo(1);
            assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        }
        mvc.perform(get("/api/admin/payments/review").header("Authorization", ownerToken)
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.paymentId==" + paymentId + ")].outcome")
                        .value(org.hamcrest.Matchers.hasItem("NEEDS_REVIEW")));
    }

    @Test
    void queryLoiKhiChonLaiLuuSuKienVaCongCuKhongCauHinhBaoDungLoi() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        JsonNode created = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        long paymentId = created.get("paymentId").asLong();
        QUERY_HTTP_STATUS.set(502);
        try {
            send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));
        } finally {
            QUERY_HTTP_STATUS.set(200);
        }
        assertThat(count("""
                SELECT count(*) FROM payment_gateway_events WHERE payment_id = ?
                  AND kind = 'QUERY' AND outcome = 'NEEDS_REVIEW' AND response_code = 'QUERY_ERROR'
                """, paymentId)).isEqualTo(1);
    }

    @Test
    void returnThatBaiVaIpnThanhCongDongThoiKhongThuTrung() throws Exception {
        long orderId = createdId(takeaway(line(latteM, 1)));
        String txn = tree(send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("txnRef").asString();
        Map<String, String> cancelled = signedIpnParams(txn, 55_000, "24", "02", "VNP-CANCEL");
        Map<String, String> paid = signedIpnParams(txn, 55_000, "00", "00", "VNP-PAID-" + txn);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> returned = pool.submit(() -> {
                start.await();
                performReturn(cancelled).andExpect(status().isFound());
                return null;
            });
            Future<?> ipn = pool.submit(() -> {
                start.await();
                performIpn(paid).andExpect(jsonPath("$.RspCode").value("00"));
                return null;
            });
            start.countDown();
            returned.get();
            ipn.get();
        }
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM payments WHERE order_id = ? AND status = 'PAID'",
                orderId)).isEqualTo(55_000);
        assertThat(count("""
                SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'IPN'
                  AND outcome = 'APPLIED' AND response_code = '00'
                """, txn)).isEqualTo(1);
    }

    @Test
    void ipnThatBaiSauReturnLaDuplicateConThanhCongDenMuonDuocXuLy() throws Exception {
        for (boolean replacementPaid : List.of(false, true)) {
            long orderId = createdId(takeaway(line(latteM, 1)));
            String original = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated())).get("txnRef").asString();
            Map<String, String> cancelled = signedIpnParams(original, 55_000, "24", "02", "VNP-CANCEL");
            performReturn(cancelled).andExpect(status().isFound());
            performIpn(cancelled).andExpect(jsonPath("$.RspCode").value("00"));
            performIpn(cancelled).andExpect(jsonPath("$.RspCode").value("00"));
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'IPN'
                      AND outcome = 'DUPLICATE'
                    """, original)).isEqualTo(2);
            String replacement = tree(send("/api/pos/orders/" + orderId + "/vnpay",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated())).get("txnRef").asString();
            if (replacementPaid) {
                performIpn(signedIpnParams(replacement, 55_000, "00", "00", "VNP-NEW-" + replacement))
                        .andExpect(jsonPath("$.RspCode").value("00"));
            } else {
                performReturn(signedIpnParams(replacement, 55_000, "24", "02", "VNP-NEW-CANCEL"))
                        .andExpect(status().isFound());
            }
            performIpn(signedIpnParams(original, 55_000, "00", "00", "VNP-LATE-" + original))
                    .andExpect(jsonPath("$.RspCode").value("00"));
            assertThat(count("SELECT coalesce(sum(amount), 0) FROM payments WHERE order_id = ? AND status = 'PAID'",
                    orderId)).isEqualTo(55_000);
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'IPN'
                      AND response_code = '00' AND outcome = ?
                    """, original, replacementPaid ? "NEEDS_REVIEW" : "APPLIED")).isEqualTo(1);
        }
    }

    private static void setQueryStatus(String status, String txnRef) {
        MOCK_QUERY_RESPONSE.set(Map.of(
                "vnp_ResponseCode", "00", "vnp_Message", "Query result",
                "vnp_TxnRef", txnRef, "vnp_Amount", "5500000",
                "vnp_BankCode", "", "vnp_PayDate", "", "vnp_TransactionNo", "",
                "vnp_TransactionType", "01", "vnp_TransactionStatus", status));
    }

    private org.springframework.test.web.servlet.ResultActions performReturn(Map<String, String> params) throws Exception {
        var req = get("/api/public/vnpay/return");
        for (var e : params.entrySet()) {
            req = req.param(e.getKey(), e.getValue());
        }
        return mvc.perform(req);
    }

    private org.springframework.test.web.servlet.ResultActions performIpn(Map<String, String> params) throws Exception {
        var req = get("/api/public/vnpay/ipn");
        for (var e : params.entrySet()) {
            req = req.param(e.getKey(), e.getValue());
        }
        return mvc.perform(req);
    }

    private static Map<String, String> ipnParams(String txnRef, long amountVnd, String respCode, String txnStatus,
                                                 String txnNo) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("vnp_TmnCode", TMN);
        p.put("vnp_Amount", String.valueOf(amountVnd * 100));
        p.put("vnp_BankCode", "NCB");
        p.put("vnp_OrderInfo", "Thanh toan don");
        p.put("vnp_PayDate", "20261201232000");
        p.put("vnp_ResponseCode", respCode);
        p.put("vnp_TransactionNo", txnNo);
        p.put("vnp_TransactionStatus", txnStatus);
        p.put("vnp_TxnRef", txnRef);
        return p;
    }

    private static Map<String, String> signedIpnParams(String txnRef, long amountVnd, String respCode,
                                                       String txnStatus, String txnNo) {
        Map<String, String> p = ipnParams(txnRef, amountVnd, respCode, txnStatus, txnNo);
        String signed = VnpaySigner.buildSignedQuery(p, SECRET);
        String hash = signed.substring(signed.lastIndexOf("vnp_SecureHash=") + "vnp_SecureHash=".length());
        p.put("vnp_SecureHash", hash);
        return p;
    }

    private static String signQueryResp(Map<String, Object> r) {
        String data = String.join("|",
                str(r.get("vnp_ResponseId")), str(r.get("vnp_Command")), str(r.get("vnp_ResponseCode")),
                str(r.get("vnp_Message")), str(r.get("vnp_TmnCode")), str(r.get("vnp_TxnRef")),
                str(r.get("vnp_Amount")), str(r.get("vnp_BankCode")), str(r.get("vnp_PayDate")),
                str(r.get("vnp_TransactionNo")), str(r.get("vnp_TransactionType")), str(r.get("vnp_TransactionStatus")),
                str(r.get("vnp_OrderInfo")), str(r.get("vnp_PromotionCode")), str(r.get("vnp_PromotionAmount")));
        return VnpaySigner.hmacSha512Hex(SECRET, data);
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static Map<String, String> parseQuery(String url) {
        int q = url.indexOf('?');
        String raw = url.substring(q + 1);
        Map<String, String> map = new LinkedHashMap<>();
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            map.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                    URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return map;
    }
}

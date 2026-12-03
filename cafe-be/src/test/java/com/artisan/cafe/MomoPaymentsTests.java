package com.artisan.cafe;

import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.service.impl.ExpirePaymentsJob;
import com.artisan.cafe.support.Fixtures;
import com.artisan.cafe.utils.MomoSigner;
import com.artisan.cafe.utils.VnpaySigner;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.time.OffsetDateTime;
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
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MomoPaymentsTests extends OrderTestBase {

    private static final String VNP_TMN = "TESTTMN1";
    private static final String VNP_SECRET = "TESTSECRETKEY0123456789ABCDEF0123456789";

    private static final String MOMO_PARTNER = "MOMOTEST";
    private static final String MOMO_ACCESS = "F8BBA842ECF85";
    private static final String MOMO_SECRET = "K951B6PE1waDMi640xX08PD3vg6EkVlz";

    private static final JsonMapper MAPPER = new JsonMapper();
    private static final HttpServer MOCK_SERVER;

    private static final AtomicReference<Map<String, Object>> VNP_QUERY_RESP = new AtomicReference<>();
    private static final AtomicReference<Map<String, Object>> MOMO_CREATE_RESP = new AtomicReference<>();
    private static final AtomicReference<Map<String, Object>> MOMO_QUERY_RESP = new AtomicReference<>();
    private static final AtomicReference<Map<String, Object>> MOMO_REFUND_RESP = new AtomicReference<>();
    private static final AtomicInteger MOMO_CREATE_STATUS = new AtomicInteger(200);
    private static final AtomicInteger MOMO_QUERY_STATUS = new AtomicInteger(200);
    private static final AtomicLong NEXT_TEST_TRANS_ID = new AtomicLong(9_000_000_000L);
    private static final AtomicInteger VNP_QUERY_CALLS = new AtomicInteger();
    private static final AtomicInteger MOMO_QUERY_CALLS = new AtomicInteger();
    private static final AtomicReference<Map<String, Object>> LAST_MOMO_CREATE_REQ = new AtomicReference<>();

    static {
        try {
            MOCK_SERVER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            MOCK_SERVER.createContext("/vnpay/api", exchange -> {
                VNP_QUERY_CALLS.incrementAndGet();
                byte[] reqBytes = exchange.getRequestBody().readAllBytes();
                @SuppressWarnings("unchecked")
                Map<String, Object> req = MAPPER.readValue(reqBytes, Map.class);
                Map<String, Object> resp = new LinkedHashMap<>();
                if (VNP_QUERY_RESP.get() != null) {
                    resp.putAll(VNP_QUERY_RESP.get());
                }
                resp.putIfAbsent("vnp_ResponseId", "RES-" + UUID.randomUUID().toString().substring(0, 8));
                resp.putIfAbsent("vnp_Command", req.get("vnp_Command"));
                resp.putIfAbsent("vnp_TmnCode", VNP_TMN);
                resp.putIfAbsent("vnp_TxnRef", req.get("vnp_TxnRef"));
                resp.putIfAbsent("vnp_OrderInfo", req.get("vnp_OrderInfo"));
                resp.putIfAbsent("vnp_PromotionCode", "");
                resp.putIfAbsent("vnp_PromotionAmount", "");
                String data = String.join("|",
                        s(resp.get("vnp_ResponseId")), s(resp.get("vnp_Command")), s(resp.get("vnp_ResponseCode")),
                        s(resp.get("vnp_Message")), s(resp.get("vnp_TmnCode")), s(resp.get("vnp_TxnRef")),
                        s(resp.get("vnp_Amount")), s(resp.get("vnp_BankCode")), s(resp.get("vnp_PayDate")),
                        s(resp.get("vnp_TransactionNo")), s(resp.get("vnp_TransactionType")),
                        s(resp.get("vnp_TransactionStatus")), s(resp.get("vnp_OrderInfo")),
                        s(resp.get("vnp_PromotionCode")), s(resp.get("vnp_PromotionAmount")));
                resp.put("vnp_SecureHash", VnpaySigner.hmacSha512Hex(VNP_SECRET, data));
                writeJson(exchange, 200, resp);
            });
            MOCK_SERVER.createContext("/momo/create", exchange -> {
                byte[] reqBytes = exchange.getRequestBody().readAllBytes();
                @SuppressWarnings("unchecked")
                Map<String, Object> req = MAPPER.readValue(reqBytes, Map.class);
                LAST_MOMO_CREATE_REQ.set(req);
                int statusCode = MOMO_CREATE_STATUS.get();
                if (statusCode != 200) {
                    writeJson(exchange, statusCode, Map.of("message", "MoMo unavailable"));
                    return;
                }
                Map<String, Object> resp = new LinkedHashMap<>();
                if (MOMO_CREATE_RESP.get() != null) {
                    resp.putAll(MOMO_CREATE_RESP.get());
                }
                String orderId = s(req.get("orderId"));
                resp.putIfAbsent("partnerCode", MOMO_PARTNER);
                resp.putIfAbsent("orderId", orderId);
                resp.putIfAbsent("requestId", req.get("requestId"));
                resp.putIfAbsent("amount", req.get("amount"));
                resp.putIfAbsent("resultCode", 0);
                resp.putIfAbsent("message", "Successful.");
                resp.putIfAbsent("payUrl", "https://test-payment.momo.vn/pay/" + orderId);
                resp.putIfAbsent("qrCodeUrl", "https://test-payment.momo.vn/qr/" + orderId);
                resp.putIfAbsent("deeplink", "momo://pay?orderId=" + orderId);
                writeJson(exchange, 200, resp);
            });
            MOCK_SERVER.createContext("/momo/query", exchange -> {
                MOMO_QUERY_CALLS.incrementAndGet();
                if (MOMO_QUERY_STATUS.get() != 200) {
                    exchange.getRequestBody().readAllBytes();
                    writeJson(exchange, 502, Map.of("message", "Unavailable"));
                    return;
                }
                byte[] reqBytes = exchange.getRequestBody().readAllBytes();
                @SuppressWarnings("unchecked")
                Map<String, Object> req = MAPPER.readValue(reqBytes, Map.class);
                Map<String, Object> resp = new LinkedHashMap<>();
                if (MOMO_QUERY_RESP.get() != null) {
                    resp.putAll(MOMO_QUERY_RESP.get());
                }
                resp.putIfAbsent("partnerCode", MOMO_PARTNER);
                resp.putIfAbsent("orderId", req.get("orderId"));
                resp.putIfAbsent("requestId", req.get("requestId"));
                resp.putIfAbsent("resultCode", 1006);
                resp.putIfAbsent("message", "User denied");
                writeJson(exchange, 200, resp);
            });
            MOCK_SERVER.createContext("/momo/refund", exchange -> {
                byte[] reqBytes = exchange.getRequestBody().readAllBytes();
                @SuppressWarnings("unchecked")
                Map<String, Object> req = MAPPER.readValue(reqBytes, Map.class);
                Map<String, Object> resp = new LinkedHashMap<>();
                if (MOMO_REFUND_RESP.get() != null) {
                    resp.putAll(MOMO_REFUND_RESP.get());
                }
                resp.putIfAbsent("partnerCode", MOMO_PARTNER);
                resp.putIfAbsent("orderId", req.get("orderId"));
                resp.putIfAbsent("requestId", req.get("requestId"));
                resp.putIfAbsent("amount", req.get("amount"));
                resp.putIfAbsent("transId", req.get("transId"));
                resp.putIfAbsent("resultCode", 0);
                resp.putIfAbsent("message", "Successful.");
                writeJson(exchange, 200, resp);
            });
            MOCK_SERVER.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void gatewayProps(DynamicPropertyRegistry r) {
        String base = "http://127.0.0.1:" + MOCK_SERVER.getAddress().getPort();
        r.add("app.vnpay.tmn-code", () -> VNP_TMN);
        r.add("app.vnpay.hash-secret", () -> VNP_SECRET);
        r.add("app.vnpay.api-url", () -> base + "/vnpay/api");
        r.add("app.momo.partner-code", () -> MOMO_PARTNER);
        r.add("app.momo.access-key", () -> MOMO_ACCESS);
        r.add("app.momo.secret-key", () -> MOMO_SECRET);
        r.add("app.momo.create-url", () -> base + "/momo/create");
        r.add("app.momo.query-url", () -> base + "/momo/query");
        r.add("app.momo.refund-url", () -> base + "/momo/refund");
    }

    @Autowired
    AppProperties props;
    @Autowired
    ExpirePaymentsJob expirePaymentsJob;

    private String managerCode;
    private String managerPin;
    private String managerToken;
    private String register;
    private long exact189800;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        managerCode = Fixtures.unique("MGR");
        managerPin = "654321";
        String username = Fixtures.unique("mgr");
        fixtures.employee(managerCode, username, PASSWORD, managerPin, "MANAGER");
        managerToken = fixtures.token(username, PASSWORD);
        register = Fixtures.unique("POS");
        fixtures.openCashShift(cashierId, register, 1_000_000);
        long cat = fixtures.category(Fixtures.unique("MMCAT"));
        long prod = fixtures.product(cat, Fixtures.unique("MMP"), "Combo 189.8k");
        exact189800 = fixtures.variant(prod, "M", 189_800);
    }

    @AfterAll
    void stopMock() {
        MOCK_SERVER.stop(0);
    }

    @Test
    void danhSachCongChiHienCongDaCauHinhTheoThuTuMacDinh() throws Exception {
        mvc.perform(get("/api/public/payment-gateways"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].provider").value("VNPAY"))
                .andExpect(jsonPath("$[1].provider").value("MOMO"))
                .andExpect(jsonPath("$[1].name").value("MoMo"));

        String savedTmn = props.getVnpay().getTmnCode();
        try {
            props.getVnpay().setTmnCode("");
            mvc.perform(get("/api/public/payment-gateways"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].provider").value("MOMO"));
        } finally {
            props.getVnpay().setTmnCode(savedTmn);
        }
    }

    @Test
    void publicMomoIpn10LanSongSongSaiChuKySaiTienKhongCoMaVaReturnUrl() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);

        Map<String, Object> webBody = Map.of(
                "channel", "TAKEAWAY",
                "guestName", "Khách MoMo",
                "guestPhone", "0900000015",
                "items", List.of(line(latteM, 1)));
        JsonNode webOrder = tree(send("/api/public/orders", null, webBody, UUID.randomUUID())
                .andExpect(status().isCreated()));
        String guestToken = webOrder.get("guestToken").asString();

        JsonNode created = tree(send("/api/public/orders/" + guestToken + "/momo", null, null, UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("MOMO"))
                .andExpect(jsonPath("$.amount").value(55_000))
                .andExpect(jsonPath("$.paymentUrl").isNotEmpty())
                .andExpect(jsonPath("$.qrCodeUrl").isNotEmpty()));
        long orderId = created.get("orderId").asLong();
        String txnRef = created.get("txnRef").asString();

        // Kiểm tra chữ ký tạo giao dịch gửi tới MoMo hợp lệ
        Map<String, Object> sent = LAST_MOMO_CREATE_REQ.get();
        assertThat(sent.get("requestType")).isEqualTo("captureWallet");
        assertThat(sent.get("signature")).isEqualTo(MomoSigner.signCreate(
                MOMO_ACCESS, s(sent.get("amount")), s(sent.get("extraData")), s(sent.get("ipnUrl")),
                s(sent.get("orderId")), s(sent.get("orderInfo")), MOMO_PARTNER,
                s(sent.get("redirectUrl")), s(sent.get("requestId")), "captureWallet", MOMO_SECRET));

        // Sai chữ ký -> 400 và lưu bản ghi REJECTED
        Map<String, Object> badSig = momoIpnBody(txnRef, 55_000, 0, 900111L);
        badSig.put("signature", "0".repeat(64));
        send("/api/public/momo/ipn", null, badSig, null).andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE provider = 'MOMO' AND txn_ref = ? AND outcome = 'REJECTED' AND NOT signature_valid", txnRef))
                .isEqualTo(1);

        // Mã giao dịch không tồn tại -> 400 + lưu bản ghi
        String missingTxn = "MM-MISSING-" + UUID.randomUUID();
        send("/api/public/momo/ipn", null, momoIpnBody(missingTxn, 55_000, 0, 900112L), null)
                .andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE provider = 'MOMO' AND txn_ref = ? AND outcome = 'REJECTED'", missingTxn))
                .isEqualTo(1);

        // Sai số tiền -> 400 + không đổi trạng thái
        send("/api/public/momo/ipn", null, momoIpnBody(txnRef, 54_000, 0, 900113L), null)
                .andExpect(status().isBadRequest());
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        assertThat(orderValue(orderId, "status")).isEqualTo("PENDING");

        // 10 IPN hợp lệ đồng thời -> 1 APPLIED, 9 DUPLICATE, đều trả 204
        Map<String, Object> validIpn = momoIpnBody(txnRef, 55_000, 0, 900114L);
        int threads = 10;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(threads)) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<Integer> task = () -> {
                    ready.countDown();
                    start.await();
                    MvcResult res = send("/api/public/momo/ipn", null, validIpn, null).andReturn();
                    return res.getResponse().getStatus();
                };
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();
            for (Future<Integer> f : futures) {
                assertThat(f.get()).isEqualTo(204);
            }
        }
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");
        assertThat(orderValue(orderId, "status")).isEqualTo("CONFIRMED");
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE provider = 'MOMO' AND txn_ref = ? AND outcome = 'APPLIED'", txnRef)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE provider = 'MOMO' AND txn_ref = ? AND outcome = 'DUPLICATE'", txnRef)).isEqualTo(9);

        // Return URL kiểm tra chữ ký + tra cứu MoMo trước khi ghi nhận PAID
        Map<String, Object> webOrder2 = MAPPER.convertValue(
                tree(send("/api/public/orders", null, webBody, UUID.randomUUID()).andExpect(status().isCreated())),
                Map.class);
        JsonNode created2 = tree(send("/api/public/orders/" + webOrder2.get("guestToken") + "/momo",
                null, null, UUID.randomUUID()).andExpect(status().isCreated()));
        String txn2 = created2.get("txnRef").asString();
        long order2 = created2.get("orderId").asLong();

        MOMO_QUERY_RESP.set(Map.of("amount", 55_000L, "resultCode", 0, "transId", 900222L, "payType", "qr"));
        Map<String, Object> ret = momoIpnBody(txn2, 55_000, 0, 900222L);
        var req = get("/api/public/momo/return");
        ret.forEach((k, v) -> req.param(k, String.valueOf(v)));
        mvc.perform(req)
                .andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("provider=MOMO")))
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PAID")));
        assertThat(orderValue(order2, "payment_status")).isEqualTo("PAID");
    }

    @Test
    void posMomoQuyenThuMotPhanHuyChoVaChuyenCongTuVnpaySangMomo() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);

        long orderId = createdId(takeaway(line(exact189800, 1)));
        // Barista không có quyền ORDER_PAYMENT -> 403
        send("/api/pos/orders/" + orderId + "/momo", barista, null, UUID.randomUUID())
                .andExpect(status().isForbidden());

        // Thu trước 100.000đ tiền mặt, tạo MoMo QR cho đúng phần thiếu 89.800đ
        send("/api/pos/orders/" + orderId + "/payments", cashier,
                Map.of("method", "CASH", "amount", 100_000, "tendered", 100_000, "register", register),
                UUID.randomUUID())
                .andExpect(status().isCreated());

        JsonNode momoPart = tree(send("/api/pos/orders/" + orderId + "/momo", cashier,
                Map.of("amount", 89_800), UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(89_800)));
        String txn1 = momoPart.get("txnRef").asString();
        long pay1 = momoPart.get("paymentId").asLong();

        // Hủy chờ khi MoMo báo chưa trả -> FAILED -> sau đó có thể tạo lại
        MOMO_QUERY_RESP.set(Map.of("amount", 89_800L, "resultCode", 1006, "message", "Cancelled"));
        send("/api/pos/payments/" + pay1 + "/cancel", cashier, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        // Tạo lại MoMo QR, nhưng lúc hủy chờ khách vừa trả xong -> ghi nhận PAID thay vì hủy
        JsonNode momoRetry = tree(send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(89_800)));
        long pay2 = momoRetry.get("paymentId").asLong();
        MOMO_QUERY_RESP.set(Map.of("amount", 89_800L, "resultCode", 0, "transId", 900333L, "payType", "qr"));
        send("/api/pos/payments/" + pay2 + "/cancel", cashier, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.orderPaymentStatus").value("PAID"));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PAID");

        // US5.3: Đơn đang chờ VNPAY, khách đổi sang MoMo -> query VNPAY chưa trả -> hủy VNPAY rồi tạo MoMo
        long switchOrder = createdId(takeaway(line(latteM, 1)));
        JsonNode vnpCreated = tree(send("/api/pos/orders/" + switchOrder + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        long vnpPayId = vnpCreated.get("paymentId").asLong();
        VNP_QUERY_RESP.set(Map.of(
                "vnp_ResponseCode", "00", "vnp_Message", "Unpaid", "vnp_Amount", "5500000",
                "vnp_BankCode", "", "vnp_PayDate", "", "vnp_TransactionNo", "",
                "vnp_TransactionType", "01", "vnp_TransactionStatus", "02"));
        tree(send("/api/pos/orders/" + switchOrder + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("MOMO")));
        assertThat(count("SELECT count(*) FROM payments WHERE id = ? AND status = 'FAILED'", vnpPayId)).isEqualTo(1);
    }

    @Test
    void baoVeBienChuaCauHinhSoTienLoiTaoQuaHanDenMuonVaSaiCong() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);

        // Chưa cấu hình MoMo -> 409 MOMO_NOT_CONFIGURED, VNPAY vẫn hoạt động
        long orderId = createdId(takeaway(line(latteM, 1)));
        String savedPartner = props.getMomo().getPartnerCode();
        try {
            props.getMomo().setPartnerCode("");
            send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("MOMO_NOT_CONFIGURED"));
            send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                    .andExpect(status().isCreated());
        } finally {
            props.getMomo().setPartnerCode(savedPartner);
        }

        // Số tiền vượt hạn mức MoMo (<1000 hoặc >50tr) -> 400 GATEWAY_AMOUNT_OUT_OF_RANGE
        long bigOrder = createdId(takeaway(line(latteM, 1)));
        send("/api/pos/orders/" + bigOrder + "/momo", cashier, Map.of("amount", 500), UUID.randomUUID())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("GATEWAY_AMOUNT_OUT_OF_RANGE"));

        // Lỗi kết nối khi tạo MoMo -> trả 502 và KHÔNG để lại PENDING treo
        MOMO_CREATE_STATUS.set(502);
        try {
            send("/api/pos/orders/" + bigOrder + "/momo", cashier, null, UUID.randomUUID())
                    .andExpect(status().isBadGateway());
            assertThat(count("SELECT count(*) FROM payments WHERE order_id = ? AND status = 'PENDING'", bigOrder)).isZero();
        } finally {
            MOMO_CREATE_STATUS.set(200);
        }

        // Quét quá hạn đi đúng từng cổng VNPAY và MoMo (US5.1)
        long vnpOrd = createdId(takeaway(line(latteM, 1)));
        long vnpPay = tree(send("/api/pos/orders/" + vnpOrd + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("paymentId").asLong();
        long momoOrd = createdId(takeaway(line(latteM, 1)));
        long momoPay = tree(send("/api/pos/orders/" + momoOrd + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("paymentId").asLong();
        owner.sql("UPDATE payments SET expires_at = now() - interval '5 minutes' WHERE id IN (?, ?)").param(vnpPay).param(momoPay).update();

        VNP_QUERY_RESP.set(Map.of(
                "vnp_ResponseCode", "00", "vnp_Message", "Unpaid", "vnp_Amount", "5500000",
                "vnp_BankCode", "", "vnp_PayDate", "", "vnp_TransactionNo", "",
                "vnp_TransactionType", "01", "vnp_TransactionStatus", "02"));
        MOMO_QUERY_RESP.set(Map.of("amount", 55_000L, "resultCode", 1005, "message", "Expired"));
        int beforeVnp = VNP_QUERY_CALLS.get();
        int beforeMomo = MOMO_QUERY_CALLS.get();
        expirePaymentsJob.expireOlderThan(OffsetDateTime.now());
        assertThat(VNP_QUERY_CALLS.get()).isGreaterThan(beforeVnp);
        assertThat(MOMO_QUERY_CALLS.get()).isGreaterThan(beforeMomo);
        assertThat(orderValue(vnpOrd, "payment_status")).isEqualTo("FAILED");
        assertThat(orderValue(momoOrd, "payment_status")).isEqualTo("FAILED");

        // US5.2: IPN định dạng MoMo gửi mã giao dịch của VNPAY -> từ chối + lưu bản ghi
        String vnpTxn = owner.sql("SELECT provider_txn_ref FROM payments WHERE id = ?").param(vnpPay).query(String.class).single();
        send("/api/public/momo/ipn", null, momoIpnBody(vnpTxn, 55_000, 0, 900999L), null)
                .andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE provider = 'MOMO' AND txn_ref = ? AND outcome = 'REJECTED'", vnpTxn))
                .isEqualTo(1);

        // US3.4: Thành công đến muộn khi đơn đã hủy -> NEEDS_REVIEW với provider = MOMO
        String momoTxn = owner.sql("SELECT provider_txn_ref FROM payments WHERE id = ?").param(momoPay).query(String.class).single();
        owner.sql("UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Hủy muộn' WHERE id = ?").param(momoOrd).update();
        send("/api/public/momo/ipn", null, momoIpnBody(momoTxn, 55_000, 0, 900777L), null)
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE provider = 'MOMO' AND txn_ref = ? AND outcome = 'NEEDS_REVIEW'", momoTxn))
                .isEqualTo(1);
    }

    @Test
    void hoanTienQuaMomoMotPhanToanPhanVaChongHoanVuotMucSongSong() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);

        long orderId = createdId(takeaway(line(latteM, 1)));
        JsonNode created = tree(send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        long paymentId = created.get("paymentId").asLong();
        String txnRef = created.get("txnRef").asString();
        send("/api/public/momo/ipn", null, momoIpnBody(txnRef, 55_000, 0, 900555L), null)
                .andExpect(status().isNoContent());

        // MoMo từ chối -> 502, không ghi payment_refunds
        MOMO_REFUND_RESP.set(Map.of("resultCode", 99, "message", "Refund rejected"));
        send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                Map.of("amount", 20_000, "reason", "Thử từ chối", "method", "BANK_QR"),
                UUID.randomUUID())
                .andExpect(status().isBadGateway());
        assertThat(count("SELECT count(*) FROM payment_refunds WHERE payment_id = ?", paymentId)).isZero();

        // Hai yêu cầu hoàn 40.000đ song song -> 1 thành công, 1 409 REFUND_EXCEEDS
        MOMO_REFUND_RESP.set(Map.of("resultCode", 0, "message", "Successful."));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                        Map.of("amount", 40_000, "reason", "Hoàn lần 1", "method", "BANK_QR"),
                        UUID.randomUUID()).andReturn().getResponse().getStatus();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return send("/api/pos/payments/" + paymentId + "/refunds", managerToken,
                        Map.of("amount", 40_000, "reason", "Hoàn lần 2", "method", "BANK_QR"),
                        UUID.randomUUID()).andReturn().getResponse().getStatus();
            });
            ready.await();
            start.countDown();
            statuses.add(f1.get());
            statuses.add(f2.get());
        }
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM payment_refunds WHERE payment_id = ?", paymentId))
                .isEqualTo(40_000);
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE provider = 'MOMO' AND payment_id = ? AND kind = 'REFUND' AND outcome = 'APPLIED'", paymentId))
                .isEqualTo(1);
    }

    @Test
    void momoReturnHuyDaKyKhongQueryChoThuLaiVaIpnMoHoChoXemXet() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);
        long orderId = createdId(takeaway(line(latteM, 1)));
        String txn = tree(send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("txnRef").asString();
        for (int code : List.of(9000, 1000, 7000, 7002, 99)) {
            send("/api/public/momo/ipn", null, momoIpnBody(txn, 55_000, code, 900111L), null)
                    .andExpect(status().isNoContent());
        }
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'IPN' AND outcome = 'NEEDS_REVIEW'", txn))
                .isEqualTo(5);
        Map<String, Object> cancelled = momoIpnBody(txn, 55_000, 1006, 900111L);
        int before = MOMO_QUERY_CALLS.get();
        var ret = get("/api/public/momo/return");
        cancelled.forEach((k, v) -> ret.param(k, String.valueOf(v)));
        mvc.perform(ret).andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=FAILED")));
        mvc.perform(ret).andExpect(status().isFound());
        assertThat(MOMO_QUERY_CALLS.get()).isEqualTo(before);
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN' AND outcome = 'DUPLICATE'", txn))
                .isEqualTo(1);
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("FAILED");
        send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.amount").value(55_000));
    }

    @Test
    void momoReturnQueryLoiKhongTraJsonVaKhongGhiNhanPaid() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);
        long orderId = createdId(takeaway(line(latteM, 1)));
        String txn = tree(send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("txnRef").asString();
        MOMO_QUERY_RESP.set(Map.of("resultCode", 9000, "amount", 55_000L));
        var callback = momoIpnBody(txn, 55_000, 0, 900222L);
        var ret = get("/api/public/momo/return");
        callback.forEach((k, v) -> ret.param(k, String.valueOf(v)));
        mvc.perform(ret).andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PENDING")));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        MOMO_QUERY_STATUS.set(502);
        try {
            mvc.perform(ret).andExpect(status().isFound())
                    .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=PENDING")));
        } finally {
            MOMO_QUERY_STATUS.set(200);
        }
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN' AND outcome = 'NEEDS_REVIEW' AND response_code = 'QUERY_ERROR'", txn))
                .isEqualTo(1);
    }

    @Test
    void momoQuery1000ChoDoiSangVnpayVaHuyChoTaiQuay() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);
        MOMO_QUERY_RESP.set(Map.of("resultCode", 1000, "amount", 55_000L));

        long switchOrder = createdId(takeaway(line(latteM, 1)));
        JsonNode old = tree(send("/api/pos/orders/" + switchOrder + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        send("/api/pos/orders/" + switchOrder + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("VNPAY"))
                .andExpect(jsonPath("$.amount").value(55_000));
        assertThat(count("SELECT count(*) FROM payments WHERE id = ? AND status = 'FAILED'",
                old.get("paymentId").asLong())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'QUERY' AND outcome = 'APPLIED'",
                old.get("txnRef").asString())).isEqualTo(1);

        long cancelOrder = createdId(takeaway(line(latteM, 1)));
        JsonNode pending = tree(send("/api/pos/orders/" + cancelOrder + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated()));
        send("/api/pos/payments/" + pending.get("paymentId").asLong() + "/cancel", cashier, null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));
        assertThat(count("SELECT count(*) FROM payments WHERE id = ? AND status = 'FAILED'",
                pending.get("paymentId").asLong())).isEqualTo(1);
    }

    @Test
    void momoReturnSaiChuKySaiTienVaIpnThatBaiLapDuocGhiDung() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);
        long orderId = createdId(takeaway(line(latteM, 1)));
        String txn = tree(send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("txnRef").asString();
        Map<String, Object> badSignature = momoIpnBody(txn, 55_000, 1006, 900111L);
        badSignature.put("signature", "0".repeat(64));
        performMomoReturn(badSignature).andExpect(status().isFound());
        performMomoReturn(momoIpnBody(txn, 54_000, 1006, 900111L)).andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("status=REJECTED")));
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("PENDING");
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'RETURN' AND outcome = 'REJECTED'",
                txn)).isEqualTo(2);
        Map<String, Object> cancelled = momoIpnBody(txn, 55_000, 1006, 900111L);
        performMomoReturn(cancelled).andExpect(status().isFound());
        send("/api/public/momo/ipn", null, cancelled, null).andExpect(status().isNoContent());
        send("/api/public/momo/ipn", null, cancelled, null).andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'IPN' AND outcome = 'DUPLICATE'",
                txn)).isEqualTo(2);
        assertThat(orderValue(orderId, "payment_status")).isEqualTo("FAILED");
    }

    @Test
    void momoReturnThatBaiVaIpnThanhCongDongThoiKhongThuTrung() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);
        long orderId = createdId(takeaway(line(latteM, 1)));
        String txn = tree(send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated())).get("txnRef").asString();
        Map<String, Object> cancelled = momoIpnBody(txn, 55_000, 1006, 900111L);
        Map<String, Object> paid = momoIpnBody(txn, 55_000, 0, NEXT_TEST_TRANS_ID.incrementAndGet());
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> returned = pool.submit(() -> {
                start.await();
                performMomoReturn(cancelled).andExpect(status().isFound());
                return null;
            });
            Future<?> ipn = pool.submit(() -> {
                start.await();
                send("/api/public/momo/ipn", null, paid, null).andExpect(status().isNoContent());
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
                  AND response_code = '0' AND outcome = 'APPLIED'
                """, txn)).isEqualTo(1);
    }

    @Test
    void momoIpnThanhCongDenMuonSauKhiDaTaoGiaoDichThayThe() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);
        for (boolean replacementPaid : List.of(false, true)) {
            long orderId = createdId(takeaway(line(latteM, 1)));
            String original = tree(send("/api/pos/orders/" + orderId + "/momo",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated())).get("txnRef").asString();
            performMomoReturn(momoIpnBody(original, 55_000, 1006, 900111L))
                    .andExpect(status().isFound());
            String replacement = tree(send("/api/pos/orders/" + orderId + "/momo",
                    cashier, null, UUID.randomUUID()).andExpect(status().isCreated())).get("txnRef").asString();
            if (replacementPaid) {
                send("/api/public/momo/ipn", null, momoIpnBody(replacement, 55_000, 0,
                                NEXT_TEST_TRANS_ID.incrementAndGet()), null)
                        .andExpect(status().isNoContent());
            } else {
                performMomoReturn(momoIpnBody(replacement, 55_000, 1006, 900222L))
                        .andExpect(status().isFound());
            }
            send("/api/public/momo/ipn", null, momoIpnBody(original, 55_000, 0,
                            NEXT_TEST_TRANS_ID.incrementAndGet()), null)
                    .andExpect(status().isNoContent());
            assertThat(count("SELECT coalesce(sum(amount), 0) FROM payments WHERE order_id = ? AND status = 'PAID'",
                    orderId)).isEqualTo(55_000);
            assertThat(count("""
                    SELECT count(*) FROM payment_gateway_events WHERE txn_ref = ? AND kind = 'IPN'
                      AND response_code = '0' AND outcome = ?
                    """, original, replacementPaid ? "NEEDS_REVIEW" : "APPLIED")).isEqualTo(1);
        }
    }

    @Test
    void congCuKhongCauHinhBaoChuaXacDinhKetQua() throws Exception {
        MOMO_CREATE_STATUS.set(200);
        MOMO_CREATE_RESP.set(null);
        long orderId = createdId(takeaway(line(latteM, 1)));
        send("/api/pos/orders/" + orderId + "/vnpay", cashier, null, UUID.randomUUID())
                .andExpect(status().isCreated());
        String saved = props.getVnpay().getTmnCode();
        try {
            props.getVnpay().setTmnCode("");
            send("/api/pos/orders/" + orderId + "/momo", cashier, null, UUID.randomUUID())
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"))
                    .andExpect(jsonPath("$.message").value(
                            org.hamcrest.Matchers.containsString(
                                    "Giao dịch VNPAY trước của đơn chưa xác định được kết quả. Vui lòng thử lại sau ít phút.")));
        } finally {
            props.getVnpay().setTmnCode(saved);
        }
    }

    private org.springframework.test.web.servlet.ResultActions performMomoReturn(Map<String, Object> params)
            throws Exception {
        var request = get("/api/public/momo/return");
        params.forEach((k, v) -> request.param(k, String.valueOf(v)));
        return mvc.perform(request);
    }

    private String issueRefundApproval(long paymentId) throws Exception {
        JsonNode res = tree(send("/api/pos/approvals", cashier,
                Map.of("employeeCode", managerCode, "pin", managerPin,
                        "permission", "ORDER_REFUND", "target", "payment:" + paymentId), null)
                .andExpect(status().isOk()));
        return res.get("approvalToken").asString();
    }

    private static Map<String, Object> momoIpnBody(String orderId, long amount, int resultCode, long transId) {
        String requestId = "REQ-" + orderId;
        String orderInfo = "Thanh toan don";
        String extraData = "";
        String message = resultCode == 0 ? "Successful." : "Failed";
        String orderType = "momo_wallet";
        String payType = "qr";
        long responseTime = 1700000000000L;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("partnerCode", MOMO_PARTNER);
        m.put("orderId", orderId);
        m.put("requestId", requestId);
        m.put("amount", amount);
        m.put("orderInfo", orderInfo);
        m.put("orderType", orderType);
        m.put("transId", transId);
        m.put("resultCode", resultCode);
        m.put("message", message);
        m.put("payType", payType);
        m.put("responseTime", responseTime);
        m.put("extraData", extraData);
        m.put("signature", MomoSigner.signCallback(
                MOMO_ACCESS, String.valueOf(amount), extraData, message, orderId, orderInfo, orderType,
                MOMO_PARTNER, payType, requestId, String.valueOf(responseTime),
                String.valueOf(resultCode), String.valueOf(transId), MOMO_SECRET));
        return m;
    }

    private static void writeJson(com.sun.net.httpserver.HttpExchange exchange, int status, Map<String, Object> body)
            throws IOException {
        byte[] out = MAPPER.writeValueAsBytes(body);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, out.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(out);
        }
    }

    private static String s(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}

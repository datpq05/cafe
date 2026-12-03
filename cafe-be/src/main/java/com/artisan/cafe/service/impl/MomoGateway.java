package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.service.PaymentGateway;
import com.artisan.cafe.utils.MomoSigner;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MomoGateway implements PaymentGateway {

    private static final String PARTNER_NAME = "Artisan Cafe";
    private static final String STORE_ID = "ArtisanCafe";
    // MoMo resultCode: các mã từ chối/hủy xác định; 1000/9000/7000/7002 còn đang xử lý.
    private static final Set<String> DEFINITIVE_FAILURES = Set.of(
            "1001", "1002", "1003", "1004", "1005", "1006", "1007", "1017", "1026", "4001", "4100");

    private final AppProperties props;
    private final MomoClient client;

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.MOMO;
    }

    @Override
    public boolean isConfigured() {
        return props.getMomo().isConfigured();
    }

    @Override
    public long minAmountVnd() {
        return props.getMomo().getMinAmount();
    }

    @Override
    public long maxAmountVnd() {
        return props.getMomo().getMaxAmount();
    }

    @Override
    public String createPaymentUrl(CreateUrlCommand command) {
        return createPayment(command).getPayUrl();
    }

    @Override
    public CreateGatewayResult createPayment(CreateUrlCommand command) {
        var cfg = requireConfig();
        String requestId = UUID.randomUUID().toString();
        String amount = String.valueOf(command.getAmountVnd());
        String orderInfo = safeOrderInfo(command.getOrderInfo());
        String extraData = "";
        String requestType = cfg.resolvedRequestType();
        String signature = MomoSigner.signCreate(
                cfg.getAccessKey(),
                amount,
                extraData,
                cfg.getIpnUrl(),
                command.getTxnRef(),
                orderInfo,
                cfg.getPartnerCode(),
                cfg.getReturnUrl(),
                requestId,
                requestType,
                cfg.getSecretKey());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("partnerCode", cfg.getPartnerCode());
        body.put("partnerName", PARTNER_NAME);
        body.put("storeId", STORE_ID);
        body.put("requestId", requestId);
        body.put("amount", command.getAmountVnd());
        body.put("orderId", command.getTxnRef());
        body.put("orderInfo", orderInfo);
        body.put("redirectUrl", cfg.getReturnUrl());
        body.put("ipnUrl", cfg.getIpnUrl());
        body.put("lang", "vi");
        body.put("extraData", extraData);
        body.put("requestType", requestType);
        body.put("signature", signature);

        Map<String, Object> raw = client.postJson(cfg.getCreateUrl(), body);
        String resultCode = str(raw.get("resultCode"));
        String payUrl = blankToNull(str(raw.get("payUrl")));
        if (!"0".equals(resultCode) || payUrl == null) {
            String message = blankToNull(str(raw.get("message")));
            throw new AppException(ErrorCode.PAYMENT_GATEWAY_ERROR,
                    message != null ? "MoMo từ chối tạo giao dịch: " + message : "MoMo không trả liên kết thanh toán");
        }
        return new CreateGatewayResult(
                payUrl,
                blankToNull(str(raw.get("qrCodeUrl"))),
                blankToNull(str(raw.get("deeplink"))));
    }

    @Override
    public GatewayNotification parseCallback(Map<String, String> params) {
        var cfg = props.getMomo();
        boolean valid = cfg.isConfigured()
                && MomoSigner.verifyCallback(params, cfg.getAccessKey(), cfg.getSecretKey())
                && Objects.equals(cfg.getPartnerCode(), params.get("partnerCode"));
        String txnRef = params.get("orderId");
        long amountVnd = parseAmountVnd(params.get("amount"));
        String resultCode = params.get("resultCode");
        String payType = params.get("payType");
        String externalRef = blankToNull(params.get("transId"));
        boolean success = valid && "0".equals(resultCode);
        return new GatewayNotification(valid, txnRef, amountVnd, resultCode, payType,
                externalRef, success, valid && DEFINITIVE_FAILURES.contains(resultCode), sanitizePayload(params));
    }

    @Override
    public GatewayQueryResult queryTransaction(QueryCommand command) {
        var cfg = requireConfig();
        String requestId = command.getRequestId() != null && !command.getRequestId().isBlank()
                ? command.getRequestId()
                : UUID.randomUUID().toString();
        String signature = MomoSigner.signQuery(
                cfg.getAccessKey(),
                command.getTxnRef(),
                cfg.getPartnerCode(),
                requestId,
                cfg.getSecretKey());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("partnerCode", cfg.getPartnerCode());
        body.put("requestId", requestId);
        body.put("orderId", command.getTxnRef());
        body.put("lang", "vi");
        body.put("signature", signature);

        Map<String, Object> raw = client.postJson(cfg.getQueryUrl(), body);
        boolean partnerMatch = raw.get("partnerCode") == null
                || Objects.equals(cfg.getPartnerCode(), str(raw.get("partnerCode")));
        boolean orderMatch = raw.get("orderId") == null
                || Objects.equals(command.getTxnRef(), str(raw.get("orderId")));
        String resultCode = str(raw.get("resultCode"));
        boolean valid = partnerMatch && orderMatch && resultCode != null && !resultCode.isBlank();
        long amountVnd = parseAmountVnd(str(raw.get("amount")));
        String payType = str(raw.get("payType"));
        String externalRef = blankToNull(str(raw.get("transId")));
        boolean paid = valid && "0".equals(resultCode);
        // 1000 = đã tạo, chờ khách xác nhận: chưa trả nên có thể hủy; thành công đến muộn được xử lý riêng.
        boolean notPaidYet = valid && !"0".equals(resultCode)
                && ("1000".equals(resultCode) || "1003".equals(resultCode)
                || "1005".equals(resultCode) || "1006".equals(resultCode)
                || "42".equals(resultCode) || "1001".equals(resultCode));
        return new GatewayQueryResult(valid, str(raw.get("orderId")), amountVnd,
                resultCode, payType, externalRef, paid, notPaidYet, raw);
    }

    @Override
    public GatewayRefundResult refundTransaction(RefundCommand command) {
        var cfg = requireConfig();
        Long transId = parsePositiveLong(command.getExternalRef());
        if (transId == null) {
            throw new AppException(ErrorCode.PAYMENT_GATEWAY_ERROR,
                    "Giao dịch MoMo thiếu mã tham chiếu transId để hoàn tiền");
        }
        String requestId = command.getRequestId() != null && !command.getRequestId().isBlank()
                ? command.getRequestId()
                : UUID.randomUUID().toString();
        String refundOrderId = "REF-" + requestId;
        String amount = String.valueOf(command.getAmountVnd());
        String description = safeOrderInfo(command.getOrderInfo());
        String signature = MomoSigner.signRefund(
                cfg.getAccessKey(),
                amount,
                description,
                refundOrderId,
                cfg.getPartnerCode(),
                requestId,
                String.valueOf(transId),
                cfg.getSecretKey());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("partnerCode", cfg.getPartnerCode());
        body.put("orderId", refundOrderId);
        body.put("requestId", requestId);
        body.put("amount", command.getAmountVnd());
        body.put("transId", transId);
        body.put("lang", "vi");
        body.put("description", description);
        body.put("signature", signature);

        Map<String, Object> raw = client.postJson(cfg.getRefundUrl(), body);
        boolean partnerMatch = raw.get("partnerCode") == null
                || Objects.equals(cfg.getPartnerCode(), str(raw.get("partnerCode")));
        String resultCode = str(raw.get("resultCode"));
        boolean valid = partnerMatch && resultCode != null;
        boolean accepted = valid && "0".equals(resultCode);
        return new GatewayRefundResult(accepted, valid, resultCode, str(raw.get("message")), raw);
    }

    private AppProperties.Momo requireConfig() {
        var cfg = props.getMomo();
        if (!cfg.isConfigured()) {
            throw new AppException(ErrorCode.MOMO_NOT_CONFIGURED, "Chưa cấu hình cổng thanh toán MoMo");
        }
        return cfg;
    }

    private static String safeOrderInfo(String info) {
        return info == null || info.isBlank() ? "Thanh toán đơn hàng Artisan Cafe" : info.trim();
    }

    private static long parseAmountVnd(String rawAmount) {
        if (rawAmount == null || rawAmount.isBlank()) {
            return -1;
        }
        try {
            long value = Long.parseLong(rawAmount.trim());
            return value >= 0 ? value : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static Long parsePositiveLong(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            long value = Long.parseLong(raw.trim());
            return value > 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Map<String, Object> sanitizePayload(Map<String, String> params) {
        Map<String, Object> map = new LinkedHashMap<>();
        params.forEach(map::put);
        return map;
    }

    private static String str(Object value) {
        return value == null ? null : Objects.toString(value);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

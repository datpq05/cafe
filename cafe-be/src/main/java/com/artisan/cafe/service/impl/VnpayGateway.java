package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.service.PaymentGateway;
import com.artisan.cafe.utils.VnpaySigner;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class VnpayGateway implements PaymentGateway {

    private static final String VERSION = "2.1.0";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VNPAY_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    // VNPAY sandbox: https://sandbox.vnpayment.vn/apis/docs/bang-ma-loi/ (07/99 không xác nhận thất bại).
    private static final Set<String> DEFINITIVE_FAILURES =
            Set.of("09", "10", "11", "12", "13", "24", "51", "65", "75", "79");

    private final AppProperties props;
    private final VnpayClient client;

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.VNPAY;
    }

    @Override
    public boolean isConfigured() {
        return props.getVnpay().isConfigured();
    }

    @Override
    public long minAmountVnd() {
        return props.getVnpay().getMinAmount();
    }

    @Override
    public long maxAmountVnd() {
        return props.getVnpay().getMaxAmount();
    }

    @Override
    public String createPaymentUrl(CreateUrlCommand command) {
        var cfg = requireConfig();
        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_Version", VERSION);
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", cfg.getTmnCode());
        params.put("vnp_Amount", String.valueOf(command.getAmountVnd() * 100));
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", command.getTxnRef());
        params.put("vnp_OrderInfo", VnpaySigner.asciiOrderInfo(command.getOrderInfo()));
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", cfg.getReturnUrl());
        params.put("vnp_IpAddr", safeIp(command.getClientIp()));
        params.put("vnp_CreateDate", formatTime(command.getCreatedAt()));
        params.put("vnp_ExpireDate", formatTime(command.getExpiresAt()));

        String query = VnpaySigner.buildSignedQuery(params, cfg.getHashSecret());
        String base = cfg.getPayUrl();
        return base + (base.contains("?") ? "&" : "?") + query;
    }

    @Override
    public GatewayNotification parseCallback(Map<String, String> params) {
        var cfg = props.getVnpay();
        boolean valid = cfg.isConfigured() && VnpaySigner.verifyParams(params, cfg.getHashSecret());
        String txnRef = params.get("vnp_TxnRef");
        long amountVnd = parseAmountVnd(params.get("vnp_Amount"));
        String responseCode = params.get("vnp_ResponseCode");
        String txnStatus = params.get("vnp_TransactionStatus");
        String externalRef = blankToNull(params.get("vnp_TransactionNo"));
        boolean success = valid && "00".equals(responseCode) && "00".equals(txnStatus);
        return new GatewayNotification(valid, txnRef, amountVnd, responseCode, txnStatus,
                externalRef, success, valid && DEFINITIVE_FAILURES.contains(responseCode), sanitizePayload(params));
    }

    @Override
    public GatewayQueryResult queryTransaction(QueryCommand command) {
        var cfg = requireConfig();
        String createDate = formatTime(OffsetDateTime.now());
        String txnDate = formatTime(command.getTransactionDate());
        String orderInfo = VnpaySigner.asciiOrderInfo(command.getOrderInfo());
        String ip = safeIp(command.getClientIp());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("vnp_RequestId", command.getRequestId());
        body.put("vnp_Version", VERSION);
        body.put("vnp_Command", "querydr");
        body.put("vnp_TmnCode", cfg.getTmnCode());
        body.put("vnp_TxnRef", command.getTxnRef());
        body.put("vnp_TransactionDate", txnDate);
        body.put("vnp_CreateDate", createDate);
        body.put("vnp_IpAddr", ip);
        body.put("vnp_OrderInfo", orderInfo);
        body.put("vnp_SecureHash", VnpaySigner.signQueryDr(
                command.getRequestId(), VERSION, "querydr", cfg.getTmnCode(),
                command.getTxnRef(), txnDate, createDate, ip, orderInfo, cfg.getHashSecret()));

        Map<String, Object> raw = client.postTransaction(body);
        boolean valid = VnpaySigner.verifyQueryDrResponse(raw, cfg.getHashSecret());
        String responseCode = str(raw.get("vnp_ResponseCode"));
        String txnStatus = str(raw.get("vnp_TransactionStatus"));
        long amountVnd = parseAmountVnd(str(raw.get("vnp_Amount")));
        String externalRef = blankToNull(str(raw.get("vnp_TransactionNo")));
        boolean paid = valid && "00".equals(responseCode) && "00".equals(txnStatus);
        // 01 chưa hoàn tất, 02 lỗi; 04 đã đảo giao dịch và 07 nghi gian lận có thể đã trừ tiền.
        boolean notPaidYet = valid && ("91".equals(responseCode)
                || ("00".equals(responseCode) && ("01".equals(txnStatus) || "02".equals(txnStatus))));
        return new GatewayQueryResult(valid, str(raw.get("vnp_TxnRef")), amountVnd,
                responseCode, txnStatus, externalRef, paid, notPaidYet, raw);
    }

    @Override
    public GatewayRefundResult refundTransaction(RefundCommand command) {
        var cfg = requireConfig();
        String createDate = formatTime(OffsetDateTime.now());
        String txnDate = formatTime(command.getTransactionDate());
        String txnType = command.isFullRefund() ? "02" : "03";
        String amount = String.valueOf(command.getAmountVnd() * 100);
        String orderInfo = VnpaySigner.asciiOrderInfo(command.getOrderInfo());
        String ip = safeIp(command.getClientIp());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("vnp_RequestId", command.getRequestId());
        body.put("vnp_Version", VERSION);
        body.put("vnp_Command", "refund");
        body.put("vnp_TmnCode", cfg.getTmnCode());
        body.put("vnp_TransactionType", txnType);
        body.put("vnp_TxnRef", command.getTxnRef());
        body.put("vnp_Amount", amount);
        body.put("vnp_TransactionNo", "");
        body.put("vnp_TransactionDate", txnDate);
        body.put("vnp_CreateBy", command.getCreatedBy());
        body.put("vnp_CreateDate", createDate);
        body.put("vnp_IpAddr", ip);
        body.put("vnp_OrderInfo", orderInfo);
        body.put("vnp_SecureHash", VnpaySigner.signRefund(
                command.getRequestId(), VERSION, "refund", cfg.getTmnCode(),
                txnType, command.getTxnRef(), amount, "", txnDate,
                command.getCreatedBy(), createDate, ip, orderInfo, cfg.getHashSecret()));

        Map<String, Object> raw = client.postTransaction(body);
        boolean valid = VnpaySigner.verifyRefundResponse(raw, cfg.getHashSecret());
        String responseCode = str(raw.get("vnp_ResponseCode"));
        String txnStatus = str(raw.get("vnp_TransactionStatus"));
        boolean accepted = valid && "00".equals(responseCode) && (txnStatus == null || txnStatus.isBlank() || "00".equals(txnStatus));
        return new GatewayRefundResult(accepted, valid, responseCode, str(raw.get("vnp_Message")), raw);
    }

    private AppProperties.Vnpay requireConfig() {
        var cfg = props.getVnpay();
        if (!cfg.isConfigured()) {
            throw new AppException(ErrorCode.VNPAY_NOT_CONFIGURED, "Chưa cấu hình cổng thanh toán VNPAY");
        }
        return cfg;
    }

    public static String formatTime(OffsetDateTime time) {
        return time.atZoneSameInstant(BUSINESS_ZONE).format(VNPAY_TIME);
    }

    private static long parseAmountVnd(String rawAmount) {
        if (rawAmount == null || rawAmount.isBlank()) {
            return -1;
        }
        try {
            long x100 = Long.parseLong(rawAmount.trim());
            return x100 % 100 == 0 ? x100 / 100 : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String safeIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return "127.0.0.1";
        }
        return "0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip) ? "127.0.0.1" : ip;
    }

    private static Map<String, Object> sanitizePayload(Map<String, String> params) {
        Map<String, Object> map = new LinkedHashMap<>();
        params.forEach((k, v) -> map.put(k, v));
        return map;
    }

    private static String str(Object value) {
        return value == null ? null : Objects.toString(value);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

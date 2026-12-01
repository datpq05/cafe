package com.artisan.cafe.utils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Hàm thuần ký và kiểm tra chữ ký HMAC-SHA512 cho VNPAY 2.1.0; không ghi khóa ra log. */
public final class VnpaySigner {

    private static final String ALGORITHM = "HmacSHA512";

    private static final List<String> QUERYDR_RESPONSE_FIELDS = List.of(
            "vnp_ResponseId", "vnp_Command", "vnp_ResponseCode", "vnp_Message",
            "vnp_TmnCode", "vnp_TxnRef", "vnp_Amount", "vnp_BankCode",
            "vnp_PayDate", "vnp_TransactionNo", "vnp_TransactionType", "vnp_TransactionStatus",
            "vnp_OrderInfo", "vnp_PromotionCode", "vnp_PromotionAmount");

    private static final List<String> REFUND_RESPONSE_FIELDS = List.of(
            "vnp_ResponseId", "vnp_Command", "vnp_ResponseCode", "vnp_Message",
            "vnp_TmnCode", "vnp_TxnRef", "vnp_Amount", "vnp_BankCode",
            "vnp_PayDate", "vnp_TransactionNo", "vnp_TransactionType", "vnp_TransactionStatus",
            "vnp_OrderInfo");

    private VnpaySigner() {
    }

    public static String buildSignedQuery(Map<String, String> params, String hashSecret) {
        String query = canonicalQuery(params);
        String secureHash = hmacSha512Hex(hashSecret, query);
        return query + "&vnp_SecureHash=" + secureHash;
    }

    public static boolean verifyParams(Map<String, String> params, String hashSecret) {
        if (params == null || hashSecret == null || hashSecret.isBlank()) {
            return false;
        }
        String received = params.get("vnp_SecureHash");
        if (received == null || received.isBlank()) {
            return false;
        }
        String expected = hmacSha512Hex(hashSecret, canonicalQuery(params));
        return constantTimeEqualsHex(expected, received);
    }

    public static String signQueryDr(String requestId, String version, String command, String tmnCode,
                                     String txnRef, String transactionDate, String createDate,
                                     String ipAddr, String orderInfo, String hashSecret) {
        String data = String.join("|",
                safe(requestId), safe(version), safe(command), safe(tmnCode), safe(txnRef),
                safe(transactionDate), safe(createDate), safe(ipAddr), safe(orderInfo));
        return hmacSha512Hex(hashSecret, data);
    }

    public static boolean verifyQueryDrResponse(Map<String, Object> response, String hashSecret) {
        return verifyPipeResponse(response, QUERYDR_RESPONSE_FIELDS, hashSecret);
    }

    public static String signRefund(String requestId, String version, String command, String tmnCode,
                                    String transactionType, String txnRef, String amount,
                                    String transactionNo, String transactionDate, String createBy,
                                    String createDate, String ipAddr, String orderInfo, String hashSecret) {
        String data = String.join("|",
                safe(requestId), safe(version), safe(command), safe(tmnCode), safe(transactionType),
                safe(txnRef), safe(amount), safe(transactionNo), safe(transactionDate),
                safe(createBy), safe(createDate), safe(ipAddr), safe(orderInfo));
        return hmacSha512Hex(hashSecret, data);
    }

    public static boolean verifyRefundResponse(Map<String, Object> response, String hashSecret) {
        return verifyPipeResponse(response, REFUND_RESPONSE_FIELDS, hashSecret);
    }

    public static String asciiOrderInfo(String text) {
        if (text == null || text.isBlank()) {
            return "Thanh toan don hang";
        }
        String replaced = text.replace('đ', 'd').replace('Đ', 'D');
        String normalized = Normalizer.normalize(replaced, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^A-Za-z0-9 _.:-]", " ")
                .trim()
                .replaceAll("\\s+", " ");
        return normalized.isEmpty() ? "Thanh toan don hang" : normalized;
    }

    private static boolean verifyPipeResponse(Map<String, Object> response, List<String> fields, String hashSecret) {
        if (response == null || hashSecret == null || hashSecret.isBlank()) {
            return false;
        }
        Object hashObj = response.get("vnp_SecureHash");
        if (hashObj == null) {
            return false;
        }
        String received = String.valueOf(hashObj);
        if (received.isBlank()) {
            return false;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                sb.append('|');
            }
            Object val = response.get(fields.get(i));
            sb.append(val == null ? "" : val);
        }
        String expected = hmacSha512Hex(hashSecret, sb.toString());
        return constantTimeEqualsHex(expected, received);
    }

    private static String canonicalQuery(Map<String, String> params) {
        TreeMap<String, String> sorted = new TreeMap<>();
        for (var entry : params.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || value == null || value.isEmpty()
                    || "vnp_SecureHash".equals(key) || "vnp_SecureHashType".equals(key)) {
                continue;
            }
            sorted.put(key, value);
        }
        StringBuilder sb = new StringBuilder();
        for (var entry : sorted.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
            sb.append('=');
            sb.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    public static String hmacSha512Hex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Không khởi tạo được HMAC-SHA512", e);
        }
    }

    private static boolean constantTimeEqualsHex(String expectedLowerHex, String actualHex) {
        byte[] a = expectedLowerHex.getBytes(StandardCharsets.UTF_8);
        byte[] b = actualHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private static String safe(String value) {
        return Objects.toString(value, "");
    }
}

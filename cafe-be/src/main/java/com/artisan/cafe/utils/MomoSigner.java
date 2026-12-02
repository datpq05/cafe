package com.artisan.cafe.utils;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Hàm thuần ký và kiểm tra chữ ký HMAC-SHA256 cho MoMo v2; không ghi khóa ra log. */
public final class MomoSigner {

    private static final String ALGORITHM = "HmacSHA256";

    private MomoSigner() {
    }

    public static String signCreate(String accessKey, String amount, String extraData, String ipnUrl,
                                    String orderId, String orderInfo, String partnerCode,
                                    String redirectUrl, String requestId, String requestType,
                                    String secretKey) {
        String raw = "accessKey=" + safe(accessKey)
                + "&amount=" + safe(amount)
                + "&extraData=" + safe(extraData)
                + "&ipnUrl=" + safe(ipnUrl)
                + "&orderId=" + safe(orderId)
                + "&orderInfo=" + safe(orderInfo)
                + "&partnerCode=" + safe(partnerCode)
                + "&redirectUrl=" + safe(redirectUrl)
                + "&requestId=" + safe(requestId)
                + "&requestType=" + safe(requestType);
        return hmacSha256Hex(secretKey, raw);
    }

    public static String signQuery(String accessKey, String orderId, String partnerCode,
                                   String requestId, String secretKey) {
        String raw = "accessKey=" + safe(accessKey)
                + "&orderId=" + safe(orderId)
                + "&partnerCode=" + safe(partnerCode)
                + "&requestId=" + safe(requestId);
        return hmacSha256Hex(secretKey, raw);
    }

    public static String signRefund(String accessKey, String amount, String description,
                                    String orderId, String partnerCode, String requestId,
                                    String transId, String secretKey) {
        String raw = "accessKey=" + safe(accessKey)
                + "&amount=" + safe(amount)
                + "&description=" + safe(description)
                + "&orderId=" + safe(orderId)
                + "&partnerCode=" + safe(partnerCode)
                + "&requestId=" + safe(requestId)
                + "&transId=" + safe(transId);
        return hmacSha256Hex(secretKey, raw);
    }

    public static String signCallback(String accessKey, String amount, String extraData, String message,
                                      String orderId, String orderInfo, String orderType, String partnerCode,
                                      String payType, String requestId, String responseTime,
                                      String resultCode, String transId, String secretKey) {
        String raw = "accessKey=" + safe(accessKey)
                + "&amount=" + safe(amount)
                + "&extraData=" + safe(extraData)
                + "&message=" + safe(message)
                + "&orderId=" + safe(orderId)
                + "&orderInfo=" + safe(orderInfo)
                + "&orderType=" + safe(orderType)
                + "&partnerCode=" + safe(partnerCode)
                + "&payType=" + safe(payType)
                + "&requestId=" + safe(requestId)
                + "&responseTime=" + safe(responseTime)
                + "&resultCode=" + safe(resultCode)
                + "&transId=" + safe(transId);
        return hmacSha256Hex(secretKey, raw);
    }

    public static boolean verifyCallback(Map<String, ?> params, String accessKey, String secretKey) {
        if (params == null || accessKey == null || accessKey.isBlank()
                || secretKey == null || secretKey.isBlank()) {
            return false;
        }
        String received = str(params.get("signature"));
        if (received.isBlank()) {
            return false;
        }
        String expected = signCallback(
                accessKey,
                str(params.get("amount")),
                str(params.get("extraData")),
                str(params.get("message")),
                str(params.get("orderId")),
                str(params.get("orderInfo")),
                str(params.get("orderType")),
                str(params.get("partnerCode")),
                str(params.get("payType")),
                str(params.get("requestId")),
                str(params.get("responseTime")),
                str(params.get("resultCode")),
                str(params.get("transId")),
                secretKey);
        return constantTimeEqualsHex(expected, received);
    }

    public static String hmacSha256Hex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Không khởi tạo được HMAC-SHA256", e);
        }
    }

    private static boolean constantTimeEqualsHex(String expectedLowerHex, String actualHex) {
        byte[] a = expectedLowerHex.getBytes(StandardCharsets.UTF_8);
        byte[] b = actualHex.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private static String str(Object value) {
        return value == null ? "" : Objects.toString(value);
    }

    private static String safe(String value) {
        return Objects.toString(value, "");
    }
}

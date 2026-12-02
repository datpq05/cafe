package com.artisan.cafe;

import com.artisan.cafe.utils.MomoSigner;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MomoSignerTests {

    private static final String ACCESS = "MOMO_ACCESS_KEY";
    private static final String SECRET = "MOMO_SECRET_KEY_0123456789ABCDEF";
    private static final String PARTNER = "MOMO_PARTNER";

    @Test
    void kyCreateQueryRefundVaXacMinhCallbackVoiTiengVietCoDau() throws Exception {
        String orderInfo = "Thanh toán đơn Cà phê sữa đá #A1001";
        String createSig = MomoSigner.signCreate(
                ACCESS, "55000", "", "https://cafe.test/api/public/momo/ipn",
                "MM-A1001-1", orderInfo, PARTNER,
                "https://cafe.test/api/public/momo/return", "REQ-1", "captureWallet", SECRET);
        String expectedCreateRaw = "accessKey=" + ACCESS
                + "&amount=55000"
                + "&extraData="
                + "&ipnUrl=https://cafe.test/api/public/momo/ipn"
                + "&orderId=MM-A1001-1"
                + "&orderInfo=" + orderInfo
                + "&partnerCode=" + PARTNER
                + "&redirectUrl=https://cafe.test/api/public/momo/return"
                + "&requestId=REQ-1"
                + "&requestType=captureWallet";
        assertThat(createSig).isEqualTo(hmacSha256Hex(SECRET, expectedCreateRaw));

        String querySig = MomoSigner.signQuery(ACCESS, "MM-A1001-1", PARTNER, "REQ-Q1", SECRET);
        String expectedQueryRaw = "accessKey=" + ACCESS
                + "&orderId=MM-A1001-1"
                + "&partnerCode=" + PARTNER
                + "&requestId=REQ-Q1";
        assertThat(querySig).isEqualTo(hmacSha256Hex(SECRET, expectedQueryRaw));

        String refundSig = MomoSigner.signRefund(ACCESS, "55000", "Hoàn tiền đơn A1001",
                "REF-1", PARTNER, "REQ-R1", "2312345678", SECRET);
        String expectedRefundRaw = "accessKey=" + ACCESS
                + "&amount=55000"
                + "&description=Hoàn tiền đơn A1001"
                + "&orderId=REF-1"
                + "&partnerCode=" + PARTNER
                + "&requestId=REQ-R1"
                + "&transId=2312345678";
        assertThat(refundSig).isEqualTo(hmacSha256Hex(SECRET, expectedRefundRaw));

        Map<String, Object> ipn = new LinkedHashMap<>();
        ipn.put("partnerCode", PARTNER);
        ipn.put("orderId", "MM-A1001-1");
        ipn.put("requestId", "REQ-1");
        ipn.put("amount", 55000L);
        ipn.put("orderInfo", orderInfo);
        ipn.put("orderType", "momo_wallet");
        ipn.put("transId", 2312345678L);
        ipn.put("resultCode", 0);
        ipn.put("message", "Thành công.");
        ipn.put("payType", "qr");
        ipn.put("responseTime", 1700000000000L);
        ipn.put("extraData", "");
        ipn.put("signature", MomoSigner.signCallback(
                ACCESS, "55000", "", "Thành công.", "MM-A1001-1", orderInfo, "momo_wallet",
                PARTNER, "qr", "REQ-1", "1700000000000", "0", "2312345678", SECRET));

        assertThat(MomoSigner.verifyCallback(ipn, ACCESS, SECRET)).isTrue();

        // Đổi số tiền -> sai chữ ký
        Map<String, Object> tampered = new LinkedHashMap<>(ipn);
        tampered.put("amount", 54000L);
        assertThat(MomoSigner.verifyCallback(tampered, ACCESS, SECRET)).isFalse();

        // Thiếu signature hoặc sai secret -> sai chữ ký
        assertThat(MomoSigner.verifyCallback(ipn, ACCESS, "WRONG_SECRET")).isFalse();
        tampered.put("amount", 55000L);
        tampered.remove("signature");
        assertThat(MomoSigner.verifyCallback(tampered, ACCESS, SECRET)).isFalse();
    }

    private static String hmacSha256Hex(String secret, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}

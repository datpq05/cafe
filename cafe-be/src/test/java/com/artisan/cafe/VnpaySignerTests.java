package com.artisan.cafe;

import com.artisan.cafe.utils.VnpaySigner;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VnpaySignerTests {

    private static final String SECRET = "SECRETKEY0123456789ABCDEF";

    @Test
    void kyVaXacMinhThamSoVoiVectorTuTinhVaTiengViet() throws Exception {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", "TESTTMN1");
        params.put("vnp_Amount", "5500000");
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", "TXN-1001");
        params.put("vnp_OrderInfo", "Thanh toán đơn Cà phê sữa đá");
        params.put("vnp_EmptyIgnored", "");
        params.put("vnp_NullIgnored", null);

        String query = VnpaySigner.buildSignedQuery(params, SECRET);

        // Tham số rỗng và null phải bị bỏ qua; thứ tự tên tăng dần
        assertThat(query).doesNotContain("vnp_EmptyIgnored").doesNotContain("vnp_NullIgnored");
        assertThat(query).startsWith("vnp_Amount=5500000&vnp_Command=pay&vnp_CurrCode=VND");

        // Đối chiếu chữ ký tự tính độc lập với chuỗi mã hóa UTF-8 đã sắp xếp
        String expectedData = "vnp_Amount=5500000"
                + "&vnp_Command=pay"
                + "&vnp_CurrCode=VND"
                + "&vnp_OrderInfo=Thanh+to%C3%A1n+%C4%91%C6%A1n+C%C3%A0+ph%C3%AA+s%E1%BB%AFa+%C4%91%C3%A1"
                + "&vnp_TmnCode=TESTTMN1"
                + "&vnp_TxnRef=TXN-1001"
                + "&vnp_Version=2.1.0";
        String expectedHash = hmacSha512Hex(SECRET, expectedData);
        assertThat(query).endsWith("&vnp_SecureHash=" + expectedHash);

        // Xác minh callback hợp lệ (bỏ qua vnp_SecureHashType)
        Map<String, String> callback = new LinkedHashMap<>(params);
        callback.put("vnp_SecureHashType", "HMACSHA512");
        callback.put("vnp_SecureHash", expectedHash.toUpperCase());
        assertThat(VnpaySigner.verifyParams(callback, SECRET)).isTrue();

        // Đổi 1 ký tự trong số tiền -> từ chối
        Map<String, String> tampered = new LinkedHashMap<>(callback);
        tampered.put("vnp_Amount", "5500001");
        assertThat(VnpaySigner.verifyParams(tampered, SECRET)).isFalse();

        // Thiếu hoặc sai chữ ký -> từ chối
        tampered.put("vnp_Amount", "5500000");
        tampered.put("vnp_SecureHash", "0".repeat(128));
        assertThat(VnpaySigner.verifyParams(tampered, SECRET)).isFalse();
        tampered.remove("vnp_SecureHash");
        assertThat(VnpaySigner.verifyParams(tampered, SECRET)).isFalse();
    }

    @Test
    void kyVaXacMinhQueryDrVaRefund() throws Exception {
        String querySig = VnpaySigner.signQueryDr(
                "REQ-1", "2.1.0", "querydr", "TMN1", "TXN-1",
                "20261201230000", "20261201230500", "127.0.0.1", "Tra cuu don A1001", SECRET);
        String expectedQueryData = "REQ-1|2.1.0|querydr|TMN1|TXN-1|20261201230000|20261201230500|127.0.0.1|Tra cuu don A1001";
        assertThat(querySig).isEqualTo(hmacSha512Hex(SECRET, expectedQueryData));

        Map<String, Object> queryResp = new LinkedHashMap<>();
        queryResp.put("vnp_ResponseId", "RES-1");
        queryResp.put("vnp_Command", "querydr");
        queryResp.put("vnp_ResponseCode", "00");
        queryResp.put("vnp_Message", "Success");
        queryResp.put("vnp_TmnCode", "TMN1");
        queryResp.put("vnp_TxnRef", "TXN-1");
        queryResp.put("vnp_Amount", "5500000");
        queryResp.put("vnp_BankCode", "NCB");
        queryResp.put("vnp_PayDate", "20261201230100");
        queryResp.put("vnp_TransactionNo", "14000001");
        queryResp.put("vnp_TransactionType", "01");
        queryResp.put("vnp_TransactionStatus", "00");
        queryResp.put("vnp_OrderInfo", "Tra cuu don A1001");
        queryResp.put("vnp_PromotionCode", "");
        queryResp.put("vnp_PromotionAmount", "");
        String expectedQueryResp = "RES-1|querydr|00|Success|TMN1|TXN-1|5500000|NCB|20261201230100|14000001|01|00|Tra cuu don A1001||";
        queryResp.put("vnp_SecureHash", hmacSha512Hex(SECRET, expectedQueryResp));
        assertThat(VnpaySigner.verifyQueryDrResponse(queryResp, SECRET)).isTrue();

        String refundSig = VnpaySigner.signRefund(
                "REQ-2", "2.1.0", "refund", "TMN1", "02", "TXN-1", "5500000", "14000001",
                "20261201230000", "thungan", "20261201231000", "127.0.0.1", "Hoan tien don A1001", SECRET);
        String expectedRefundData = "REQ-2|2.1.0|refund|TMN1|02|TXN-1|5500000|14000001|20261201230000|thungan|20261201231000|127.0.0.1|Hoan tien don A1001";
        assertThat(refundSig).isEqualTo(hmacSha512Hex(SECRET, expectedRefundData));

        Map<String, Object> refundResp = new LinkedHashMap<>();
        refundResp.put("vnp_ResponseId", "RES-2");
        refundResp.put("vnp_Command", "refund");
        refundResp.put("vnp_ResponseCode", "00");
        refundResp.put("vnp_Message", "Success");
        refundResp.put("vnp_TmnCode", "TMN1");
        refundResp.put("vnp_TxnRef", "TXN-1");
        refundResp.put("vnp_Amount", "5500000");
        refundResp.put("vnp_BankCode", "NCB");
        refundResp.put("vnp_PayDate", "20261201231005");
        refundResp.put("vnp_TransactionNo", "14000002");
        refundResp.put("vnp_TransactionType", "02");
        refundResp.put("vnp_TransactionStatus", "00");
        refundResp.put("vnp_OrderInfo", "Hoan tien don A1001");
        String expectedRefundResp = "RES-2|refund|00|Success|TMN1|TXN-1|5500000|NCB|20261201231005|14000002|02|00|Hoan tien don A1001";
        refundResp.put("vnp_SecureHash", hmacSha512Hex(SECRET, expectedRefundResp));
        assertThat(VnpaySigner.verifyRefundResponse(refundResp, SECRET)).isTrue();
    }

    private static String hmacSha512Hex(String key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
        byte[] bytes = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}

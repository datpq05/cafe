package com.artisan.cafe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.service.PaymentGateway.CreateUrlCommand;
import com.artisan.cafe.service.impl.MomoClient;
import com.artisan.cafe.service.impl.MomoGateway;
import com.artisan.cafe.utils.MomoSigner;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Loại giao dịch MoMo lấy từ cấu hình MOMO_REQUEST_TYPE, dùng cho cả nội dung gửi và chữ ký. */
class MomoRequestTypeTests {

    private static final String SECRET = "test-secret";

    private AppProperties props(String requestType) {
        AppProperties props = new AppProperties();
        AppProperties.Momo momo = props.getMomo();
        momo.setPartnerCode("PARTNER");
        momo.setAccessKey("ACCESS");
        momo.setSecretKey(SECRET);
        momo.setRequestType(requestType);
        return props;
    }

    private Map<String, Object> create(String requestType) {
        AtomicReference<Map<String, Object>> sent = new AtomicReference<>();
        MomoClient client = mock(MomoClient.class);
        when(client.postJson(anyString(), org.mockito.ArgumentMatchers.any())).thenAnswer(inv -> {
            sent.set(new HashMap<>(inv.getArgument(1)));
            return Map.of("resultCode", 0, "payUrl", "https://test-payment.momo.vn/pay");
        });
        new MomoGateway(props(requestType), client)
                .createPayment(new CreateUrlCommand("MM-A1-1", 56_000L, "Thanh toan don A1", "127.0.0.1",
                        java.time.OffsetDateTime.now(), java.time.OffsetDateTime.now().plusMinutes(15)));
        return sent.get();
    }

    @Test
    void macDinhLaCaptureWallet() {
        assertThat(create(null).get("requestType")).isEqualTo("captureWallet");
    }

    @Test
    void payWithMethodDuocGuiVaKyDung() {
        Map<String, Object> sent = create("payWithMethod");
        assertThat(sent.get("requestType")).isEqualTo("payWithMethod");
        String expected = MomoSigner.signCreate("ACCESS", "56000", "", (String) sent.get("ipnUrl"),
                "MM-A1-1", (String) sent.get("orderInfo"), "PARTNER", (String) sent.get("redirectUrl"),
                (String) sent.get("requestId"), "payWithMethod", SECRET);
        assertThat(sent.get("signature")).isEqualTo(expected);
    }

    @Test
    void giaTriKhongHopLeBiTuChoi() {
        assertThatThrownBy(() -> props("payWithBitcoin").getMomo().resolvedRequestType())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MOMO_REQUEST_TYPE");
    }
}

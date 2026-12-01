package com.artisan.cafe.configuration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties("app")
public class AppProperties {

    @Valid
    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();
    private String devPassword;
    private String mediaDir = "./data/media";
    private Vnpay vnpay = new Vnpay();

    @Getter
    @Setter
    public static class Jwt {
        @NotBlank
        @Size(min = 32, message = "CAFE_JWT_SECRET phải dài ít nhất 32 ký tự")
        private String secret;
        @NotBlank
        private String issuer;
        @NotNull
        private Duration ttl;
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = List.of();
    }

    @Getter
    @Setter
    public static class Vnpay {
        private String tmnCode = "";
        private String hashSecret = "";
        private String payUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
        private String apiUrl = "https://sandbox.vnpayment.vn/merchant_webapi/api/transaction";
        private String returnUrl = "http://localhost:8080/api/public/vnpay/return";
        private String feReturnUrl = "http://localhost:5173/payment-result";

        public boolean isConfigured() {
            return tmnCode != null && !tmnCode.isBlank() && hashSecret != null && !hashSecret.isBlank();
        }
    }
}

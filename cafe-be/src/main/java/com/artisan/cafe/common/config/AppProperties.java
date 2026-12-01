package com.artisan.cafe.common.config;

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
}

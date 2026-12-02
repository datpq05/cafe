package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.exception.AppException;
import java.time.Duration;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Gọi API JSON của MoMo ngoài transaction với thời hạn 10 giây (FR-012). */
@Component
@Slf4j
public class MomoClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() {};

    private final RestClient rest;

    public MomoClient(RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) TIMEOUT.toMillis());
        factory.setReadTimeout((int) TIMEOUT.toMillis());
        this.rest = builder
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, "ArtisanCafe/1.0")
                .build();
    }

    public Map<String, Object> postJson(String url, Map<String, Object> payload) {
        try {
            Map<String, Object> response = rest.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(MAP_TYPE);
            return response == null ? Map.of() : response;
        } catch (RestClientException e) {
            log.warn("Lỗi kết nối cổng MoMo: {}", e.getMessage());
            throw new AppException(ErrorCode.PAYMENT_GATEWAY_ERROR, "Không kết nối được cổng thanh toán MoMo");
        }
    }
}

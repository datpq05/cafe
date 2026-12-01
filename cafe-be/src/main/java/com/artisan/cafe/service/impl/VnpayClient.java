package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.exception.AppException;
import java.time.Duration;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Gọi API JSON của VNPAY ngoài transaction với thời hạn 10 giây (FR-004). */
@Component
@Slf4j
public class VnpayClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() {};

    private final AppProperties props;
    private final RestClient rest;

    public VnpayClient(AppProperties props, RestClient.Builder builder) {
        this.props = props;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) TIMEOUT.toMillis());
        factory.setReadTimeout((int) TIMEOUT.toMillis());
        this.rest = builder.requestFactory(factory).build();
    }

    public Map<String, Object> postTransaction(Map<String, Object> payload) {
        try {
            Map<String, Object> response = rest.post()
                    .uri(props.getVnpay().getApiUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(MAP_TYPE);
            return response == null ? Map.of() : response;
        } catch (RestClientException e) {
            log.warn("Lỗi kết nối cổng VNPAY: {}", e.getMessage());
            throw new AppException(ErrorCode.PAYMENT_GATEWAY_ERROR, "Không kết nối được cổng thanh toán");
        }
    }
}

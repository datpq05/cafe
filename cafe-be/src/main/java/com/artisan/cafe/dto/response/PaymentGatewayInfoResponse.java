package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.PaymentProvider;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class PaymentGatewayInfoResponse {

    private final PaymentProvider provider;
    private final String name;
    private final long minAmount;
    private final long maxAmount;
}

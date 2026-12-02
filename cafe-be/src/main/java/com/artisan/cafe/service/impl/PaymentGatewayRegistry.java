package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.dto.response.PaymentGatewayInfoResponse;
import com.artisan.cafe.service.PaymentGateway;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Định tuyến thao tác thanh toán tới đúng PaymentGateway của từng giao dịch. */
@Component
public class PaymentGatewayRegistry {

    private static final List<PaymentProvider> DISPLAY_ORDER = List.of(
            PaymentProvider.VNPAY,
            PaymentProvider.MOMO);

    private final Map<PaymentProvider, PaymentGateway> gateways;

    public PaymentGatewayRegistry(List<PaymentGateway> implementations) {
        EnumMap<PaymentProvider, PaymentGateway> map = new EnumMap<>(PaymentProvider.class);
        for (PaymentGateway gateway : implementations) {
            map.put(gateway.provider(), gateway);
        }
        this.gateways = map;
    }

    public PaymentGateway get(PaymentProvider provider) {
        PaymentGateway gateway = gateways.get(provider);
        if (gateway == null) {
            throw new IllegalStateException("Chưa đăng ký cổng thanh toán " + provider);
        }
        return gateway;
    }

    public List<PaymentGatewayInfoResponse> availableInfos() {
        return DISPLAY_ORDER.stream()
                .map(gateways::get)
                .filter(gw -> gw != null && gw.isConfigured())
                .map(gw -> new PaymentGatewayInfoResponse(
                        gw.provider(),
                        gw.displayName(),
                        gw.minAmountVnd(),
                        gw.maxAmountVnd()))
                .toList();
    }
}

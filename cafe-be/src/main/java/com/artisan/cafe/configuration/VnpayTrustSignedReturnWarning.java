package com.artisan.cafe.configuration;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class VnpayTrustSignedReturnWarning {

    private final AppProperties properties;

    @EventListener(ApplicationReadyEvent.class)
    public void warnIfEnabled() {
        if (properties.getVnpay().isTrustSignedReturn()) {
            log.warn("VNPAY_TRUST_SIGNED_RETURN đang bật: trang trả về VNPAY ghi nhận thanh toán "
                    + "từ tham số có chữ ký khi tra cứu lỗi. Chỉ dùng khi chạy local.");
        }
    }
}

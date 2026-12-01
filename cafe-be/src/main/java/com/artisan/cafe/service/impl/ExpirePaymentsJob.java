package com.artisan.cafe.service.impl;

import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.repository.PaymentRepository;
import com.artisan.cafe.service.GatewayResultService;
import com.artisan.cafe.service.PaymentGateway;
import com.artisan.cafe.service.PaymentGateway.GatewayQueryResult;
import com.artisan.cafe.service.PaymentGateway.QueryCommand;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra các giao dịch VNPAY quá hạn: luôn tra cứu cổng ngoài transaction trước khi chuyển FAILED hoặc ghi nhận PAID.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ExpirePaymentsJob {

    private static final int BATCH = 100;

    private final PaymentRepository payments;
    private final GatewayResultService gatewayResults;
    private final PaymentGateway gateway;

    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    public int expire() {
        if (!gateway.isConfigured()) {
            return 0;
        }
        return expireOlderThan(OffsetDateTime.now());
    }

    public int expireOlderThan(OffsetDateTime cutoff) {
        if (!gateway.isConfigured()) {
            return 0;
        }
        List<Long> ids = payments.findExpiredPendingVnpayIds(cutoff, BATCH);
        int processed = 0;
        for (Long paymentId : ids) {
            var metaOpt = gatewayResults.findPaymentMetadata(paymentId);
            if (metaOpt.isEmpty()) {
                continue;
            }
            var meta = metaOpt.get();
            GatewayQueryResult queried;
            try {
                queried = gateway.queryTransaction(new QueryCommand(
                        UUID.randomUUID().toString().replace("-", ""),
                        meta.getTxnRef(),
                        meta.getCreatedAt(),
                        "127.0.0.1",
                        "Tra cuu het han don " + meta.getOrderCode()));
            } catch (AppException e) {
                log.warn("Không tra cứu được giao dịch quá hạn {}: {}", meta.getTxnRef(), e.getMessage());
                continue;
            }
            if (gatewayResults.applyExpiryQuery(paymentId, queried)) {
                processed++;
            }
        }
        if (processed > 0) {
            log.info("Đã xử lý {} giao dịch VNPAY quá hạn", processed);
        }
        return processed;
    }
}

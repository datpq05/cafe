package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.SettingReader;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hủy đơn web và đơn QR còn PENDING (chưa nhân viên xác nhận) và chưa trả quá {@code order.web_expire_minutes}, bàn được
 * giải phóng. Đơn QR đã CONFIRMED trả sau nên không hủy.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ExpireOrdersJob {

    private static final String ORDERS_TOPIC = "/topic/staff/orders";
    private static final int DEFAULT_MINUTES = 30;
    private static final int BATCH = 200;

    private final OrderRepository orders;
    private final SettingReader settings;
    private final AfterCommitPublisher publisher;

    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    @Transactional
    public int expire() {
        int minutes = settings.integer("order.web_expire_minutes", DEFAULT_MINUTES);
        if (minutes <= 0) {
            return 0;
        }
        return expireOlderThan(OffsetDateTime.now().minusMinutes(minutes), minutes);
    }

    /** Hạn chót do người gọi đưa vào để kiểm thử không phải chờ. */
    @Transactional
    public int expireOlderThan(OffsetDateTime cutoff, int minutes) {
        List<Order> expired = orders.lockExpiredWebOrders(cutoff, BATCH);
        for (Order order : expired) {
            order.setStatus(OrderStatus.CANCELLED);
            order.setCancelReason((order.getSource() == OrderSource.QR ? "Hết hạn: đơn QR chưa được nhân viên xác nhận sau "
                    : "Hết hạn: đơn web chưa thanh toán sau ") + minutes + " phút");
            orders.saveAndFlush(order);
            publisher.publish(ORDERS_TOPIC, order.getId(), OrderStatus.CANCELLED.name());
            publisher.publishQueue(order);
        }
        if (!expired.isEmpty()) {
            log.info("Đã hủy {} đơn web quá hạn", expired.size());
        }
        return expired.size();
    }
}

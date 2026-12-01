package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.dto.response.RealtimeStatusResponse;
import com.artisan.cafe.model.Order;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
@Slf4j
public class AfterCommitPublisher {

    public static final String QUEUE_TOPIC = "/topic/public/queue";

    private final SimpMessagingTemplate messaging;

    /**
     * Gửi sau khi giao dịch vật lý commit. Bỏ tin nếu rollback về savepoint tạo trước khi đăng ký tin,
     * kể cả khi giao dịch bên ngoài vẫn commit.
     * Không dùng trong giao dịch NESTED (savepoint) để đăng ký tin cho kết quả có thể bị hoàn tác riêng:
     * chỉ các savepoint tạo trước khi đăng ký mới làm bỏ tin, nên hãy đăng ký ở giao dịch ghi chính.
     */
    public void publish(String destination, long id, String status) {
        var payload = new RealtimeStatusResponse(id, status);
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Phải đăng ký tin realtime trong giao dịch ghi");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            private final Set<Object> laterSavepoints = Collections.newSetFromMap(new IdentityHashMap<>());
            private boolean discarded;

            @Override
            public void savepoint(Object savepoint) {
                laterSavepoints.add(savepoint);
            }

            @Override
            public void savepointRollback(Object savepoint) {
                if (!laterSavepoints.contains(savepoint)) {
                    discarded = true;
                }
            }

            @Override
            public void afterCommit() {
                if (discarded) {
                    return;
                }
                try {
                    messaging.convertAndSend(destination, payload);
                } catch (MessagingException e) {
                    log.warn("Không gửi được tin realtime tới {} sau commit", destination, e);
                }
            }
        });
    }

    /**
     * Báo màn hình số gọi tải lại GET /api/public/queue. Chỉ đơn mang đi có số gọi; tin không chứa mã đơn
     * hay thông tin khách.
     */
    public void publishQueue(Order order) {
        if (order.getChannel() == OrderChannel.TAKEAWAY) {
            publish(QUEUE_TOPIC, 0, "QUEUE_CHANGED");
        }
    }
}

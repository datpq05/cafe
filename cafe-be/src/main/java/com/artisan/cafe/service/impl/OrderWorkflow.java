package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.repository.SettingReader;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chuyển trạng thái đơn. Nhận đơn đã khóa FOR UPDATE, kiểm luật nghiệp vụ rồi đổi trạng thái;
 * trigger vẫn là chốt chặn cuối.
 */
@Component
@RequiredArgsConstructor
public class OrderWorkflow {

    private final SettingReader settings;
    private final NotificationWriter notifications;
    private final EntityManager em;

    /** D02: mang đi phải trả trước khi xác nhận nếu cài đặt bật; tại chỗ được trả sau. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void confirm(Order order) {
        requireStatus(order, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        if (order.getChannel() == OrderChannel.TAKEAWAY && order.getPaymentStatus() != PaymentStatus.PAID
                && settings.bool("order.takeaway_prepaid", true)) {
            throw new AppException(ErrorCode.PAYMENT_REQUIRED, "Đơn mang đi cần thanh toán trước khi xác nhận");
        }
        move(order, OrderStatus.CONFIRMED);
    }

    /** D01: chỉ hoàn thành khi đã trả đủ, cả hai kênh. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(Order order) {
        requireStatus(order, OrderStatus.READY, OrderStatus.COMPLETED);
        if (order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new AppException(ErrorCode.PAYMENT_REQUIRED, "Đơn chưa thanh toán đủ, chưa thể hoàn thành");
        }
        move(order, OrderStatus.COMPLETED);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void start(Order order) {
        requireStatus(order, OrderStatus.CONFIRMED, OrderStatus.PREPARING);
        move(order, OrderStatus.PREPARING);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void ready(Order order) {
        requireStatus(order, OrderStatus.PREPARING, OrderStatus.READY);
        move(order, OrderStatus.READY);
    }

    private static void requireStatus(Order order, OrderStatus expected, OrderStatus target) {
        if (order.getStatus() != expected) {
            throw new AppException(ErrorCode.ORDER_INVALID_TRANSITION, order.getStatus() + " -> " + target);
        }
    }

    private void move(Order order, OrderStatus target) {
        order.setStatus(target);
        em.flush();
        em.refresh(order);
        notifications.onOrderStatus(order);
    }
}

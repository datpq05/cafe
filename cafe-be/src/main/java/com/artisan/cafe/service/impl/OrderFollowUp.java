package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Luật gọi thêm món D03, dùng chung cho POS và khách quét QR. Nhận đơn đã khóa FOR UPDATE. */
@Component
@RequiredArgsConstructor
public class OrderFollowUp {

    private static final String ORDERS_TOPIC = "/topic/staff/orders";

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final AfterCommitPublisher publisher;
    private final EntityManager em;

    /**
     * Đơn còn sửa được và chưa trả thì thêm vào đơn; READY hoặc đã trả thì mở đơn mới cùng bàn trỏ về đơn cũ.
     * Đơn mang đi không mở đơn mới. Đơn mới mang {@code source} của người gọi (POS hoặc QR), không kế thừa đơn cha. Trả đơn nhận món.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Order addTo(Order order, OrderSource source, Supplier<List<OrderItem>> newLines) {
        if (isFinished(order) || order.getPaymentStatus() == PaymentStatus.PENDING
                || order.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw locked(order);
        }
        boolean followUp = order.getStatus() == OrderStatus.READY || order.getPaymentStatus() == PaymentStatus.PAID;
        if (followUp && order.getChannel() != OrderChannel.DINE_IN) {
            throw locked(order);
        }
        List<OrderItem> lines = newLines.get();
        Order target = order;
        if (followUp) {
            target = openFollowUp(order, source);
            publisher.publish(ORDERS_TOPIC, target.getId(), target.getStatus().name());
        }
        attach(target, lines);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return target;
    }

    /** Ghi tất cả dòng món cùng lúc; lỗi bất kỳ làm hỏng cả giao dịch. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void attach(Order order, List<OrderItem> lines) {
        lines.forEach(line -> line.setOrder(order));
        items.saveAllAndFlush(lines);
        lines.forEach(em::refresh);
        em.refresh(order);
    }

    private Order openFollowUp(Order parent, OrderSource source) {
        Order next = new Order();
        next.setChannel(parent.getChannel());
        next.setSource(source);
        next.setTable(parent.getTable());
        next.setParentOrderId(parent.getId());
        next.setCustomerId(parent.getCustomerId());
        next.setGuestName(parent.getGuestName());
        next.setGuestPhone(parent.getGuestPhone());
        orders.saveAndFlush(next);
        em.refresh(next);
        return next;
    }

    private static boolean isFinished(Order order) {
        return order.getStatus() == OrderStatus.COMPLETED || order.getStatus() == OrderStatus.CANCELLED;
    }

    private static AppException locked(Order order) {
        return new AppException(ErrorCode.ORDER_LOCKED, order.getCode() + " đã thanh toán hoặc kết thúc, không sửa món");
    }
}

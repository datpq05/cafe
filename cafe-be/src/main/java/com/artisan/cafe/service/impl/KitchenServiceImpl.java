package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.KitchenStatus;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.dto.response.KitchenItemResponse;
import com.artisan.cafe.dto.response.KitchenOrderResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.repository.KitchenQueueReader;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.service.KitchenService;
import com.artisan.cafe.service.OrderService;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KitchenServiceImpl implements KitchenService {

    private static final String ORDERS_TOPIC = "/topic/staff/orders";
    private static final String KITCHEN_TOPIC = "/topic/staff/kitchen";

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final OrderWorkflow workflow;
    private final OrderService orderService;
    private final KitchenQueueReader queueReader;
    private final AfterCommitPublisher publisher;
    private final EntityManager em;

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('KITCHEN_UPDATE')")
    public OrderResponse start(long orderId) {
        Order order = lock(orderId);
        workflow.start(order);
        publishBoth(order);
        return orderService.getForKitchen(orderId);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('KITCHEN_UPDATE')")
    public OrderResponse ready(long orderId) {
        Order order = lock(orderId);
        workflow.ready(order);
        publishBoth(order);
        return orderService.getForKitchen(orderId);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('KITCHEN_UPDATE')")
    public OrderResponse startItem(long orderId, long itemId) {
        Order order = lock(orderId);
        OrderItem item = items.findById(itemId).filter(i -> i.getOrder().getId().equals(order.getId()))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món"));
        if (order.getStatus() != OrderStatus.PREPARING || item.getKitchenStatus() != KitchenStatus.QUEUED) {
            throw new AppException(ErrorCode.ORDER_INVALID_TRANSITION, switch (item.getKitchenStatus()) {
                case PREPARING -> "Món đang được pha";
                case READY -> "Món đã pha xong";
                case SERVED -> "Món đã phục vụ";
                case CANCELLED -> "Món đã hủy";
                default -> "Đơn chưa ở trạng thái đang pha (" + order.getStatus() + ")";
            });
        }
        item.setKitchenStatus(KitchenStatus.PREPARING);
        em.flush();
        em.refresh(item);
        publishBoth(order);
        return orderService.getForKitchen(orderId);
    }

    @Override
    @PreAuthorize("hasAuthority('KITCHEN_UPDATE')")
    public List<KitchenOrderResponse> queue(String station) {
        Map<Long, KitchenOrderResponse> grouped = new LinkedHashMap<>();
        for (KitchenQueueReader.QueueRow row : queueReader.find(station == null || station.isBlank() ? null : station)) {
            KitchenOrderResponse group = grouped.computeIfAbsent(row.getOrderId(), id -> {
                KitchenOrderResponse g = new KitchenOrderResponse();
                g.setOrderId(id);
                g.setCode(row.getCode());
                g.setChannel(row.getChannel());
                g.setTableCode(row.getTableCode());
                g.setQueueNumber(row.getQueueNumber());
                g.setCupName(row.getCupName());
                g.setPickupAt(row.getPickupAt());
                g.setCreatedAt(row.getCreatedAt());
                return g;
            });
            group.setOverdue(group.isOverdue() || row.isOverdue());
            if (row.getCreatedAt().isBefore(group.getCreatedAt())) {
                group.setCreatedAt(row.getCreatedAt());
            }
            KitchenItemResponse item = new KitchenItemResponse();
            item.setId(row.getId());
            item.setProductName(row.getProductName());
            item.setVariantName(row.getVariantName());
            item.setQuantity(row.getQuantity());
            item.setStation(row.getStation());
            item.setKitchenStatus(row.getKitchenStatus());
            item.setNote(row.getNote());
            item.setOptions(row.getOptions());
            group.getItems().add(item);
        }
        List<KitchenOrderResponse> result = new ArrayList<>(grouped.values());
        result.sort(Comparator.comparing(KitchenOrderResponse::isOverdue).reversed()
                .thenComparing(KitchenOrderResponse::getCreatedAt));
        return result;
    }

    private void publishBoth(Order order) {
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        publisher.publish(KITCHEN_TOPIC, order.getId(), order.getStatus().name());
        publisher.publishQueue(order);
    }

    private Order lock(long id) {
        return orders.findForUpdate(id).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
    }
}

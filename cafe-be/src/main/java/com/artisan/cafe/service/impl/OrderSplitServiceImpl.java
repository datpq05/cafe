package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.KitchenStatus;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.dto.request.CancelRequest;
import com.artisan.cafe.dto.request.MergeOrdersRequest;
import com.artisan.cafe.dto.request.MoveOrderRequest;
import com.artisan.cafe.dto.request.SplitOrderRequest;
import com.artisan.cafe.dto.request.SplitPartRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.SplitOrderResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.model.CafeTable;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.model.OrderItemOption;
import com.artisan.cafe.repository.CafeTableRepository;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderPaymentReader;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.TableReservationRepository;
import com.artisan.cafe.service.ApprovalService;
import com.artisan.cafe.service.OrderService;
import com.artisan.cafe.service.OrderSplitService;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mọi thao tác khóa đơn FOR UPDATE theo mã tăng dần rồi mới khóa bàn, để hai máy thao tác chéo nhau không deadlock.
 * Tách và gộp chỉ áp dụng cho món chưa vào pha chế: món đã trừ kho gắn với trạng thái đơn của nó.
 */
@Service
@RequiredArgsConstructor
public class OrderSplitServiceImpl implements OrderSplitService {

    private static final String ORDERS_TOPIC = "/topic/staff/orders";
    private static final String CANCEL_PERMISSION = "ORDER_CANCEL";
    /** Chuyển đơn vào bàn có lịch BOOKED bắt đầu trong khoảng này là bị chặn (xem plan.md). */
    static final Duration RESERVATION_GUARD = Duration.ofMinutes(60);
    private static final List<OrderStatus> OPEN_RANK = List.of(OrderStatus.PENDING, OrderStatus.CONFIRMED,
            OrderStatus.PREPARING);

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final CafeTableRepository tables;
    private final TableReservationRepository reservations;
    private final OrderPaymentReader payments;
    private final OrderWorkflow workflow;
    private final OrderFollowUp followUp;
    private final ApprovalService approvals;
    private final OrderService orderService;
    private final AfterCommitPublisher publisher;
    private final EntityManager em;

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public SplitOrderResponse split(long orderId, SplitOrderRequest request) {
        Map<Long, Integer> wanted = wantedParts(request);
        Order order = lock(orderId);
        requireSplittable(order, "tách", Set.of(OrderStatus.PENDING, OrderStatus.CONFIRMED));
        List<OrderItem> lines = items.findByOrder(orderId);
        Map<Long, OrderItem> byId = new LinkedHashMap<>();
        lines.forEach(line -> byId.put(line.getId(), line));

        List<Long> wholeIds = new ArrayList<>();
        List<OrderItem> partialCopies = new ArrayList<>();
        Map<OrderItem, Integer> reduce = new LinkedHashMap<>();
        for (var entry : wanted.entrySet()) {
            OrderItem line = byId.get(entry.getKey());
            if (line == null) {
                throw new NotFoundException("Không tìm thấy món trong đơn");
            }
            requireNotStarted(line);
            Integer take = entry.getValue();
            if (take == null || take == line.getQuantity()) {
                wholeIds.add(line.getId());
            } else if (take > line.getQuantity()) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Số lượng tách vượt quá số lượng trong đơn");
            } else {
                reduce.put(line, take);
                partialCopies.add(copyOf(line, take));
            }
        }
        long remaining = lines.stream().filter(l -> l.getKitchenStatus() != KitchenStatus.CANCELLED).filter(l ->
                !wholeIds.contains(l.getId())).count();
        if (remaining == 0) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Phải để lại ít nhất một món trong đơn gốc");
        }

        Order child = openChild(order);
        reduce.forEach((line, take) -> line.setQuantity(line.getQuantity() - take));
        em.flush();
        followUp.attach(child, partialCopies);
        long childId = child.getId();
        if (!wholeIds.isEmpty()) {
            items.moveToOrder(wholeIds, childId);
        }
        em.flush();
        em.clear();

        Order reloaded = orders.findById(childId).orElseThrow();
        if (order.getStatus() == OrderStatus.CONFIRMED) {
            workflow.confirm(reloaded);
        }
        notifyOrder(order.getId(), order);
        notifyOrder(childId, reloaded);
        return new SplitOrderResponse(orderService.get(orderId), orderService.get(childId));
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse merge(long orderId, MergeOrdersRequest request) {
        long fromId = request.getFromOrderId();
        if (fromId == orderId) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Không gộp đơn vào chính nó");
        }
        Order low = lock(Math.min(orderId, fromId));
        Order high = lock(Math.max(orderId, fromId));
        Order target = low.getId() == orderId ? low : high;
        Order source = target == low ? high : low;

        requireSplittable(target, "gộp", Set.of(OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PREPARING));
        requireSplittable(source, "gộp", Set.of(OrderStatus.PENDING, OrderStatus.CONFIRMED));
        if (target.getChannel() != source.getChannel()) {
            throw new AppException(ErrorCode.ORDER_LOCKED, "Chỉ gộp hai đơn cùng kênh");
        }
        if (OPEN_RANK.indexOf(source.getStatus()) > OPEN_RANK.indexOf(target.getStatus())) {
            throw new AppException(ErrorCode.ORDER_LOCKED,
                    source.getCode() + " đã đi trước " + target.getCode() + " trong quy trình, không gộp được");
        }
        List<OrderItem> lines = items.findByOrder(source.getId());
        lines.stream().filter(l -> l.getKitchenStatus() != KitchenStatus.CANCELLED).forEach(
                OrderSplitServiceImpl::requireNotStarted);
        Long fromTable = source.getTable() == null ? null : source.getTable().getId();
        Long toTable = target.getTable() == null ? null : target.getTable().getId();
        String targetCode = target.getCode();

        if (!lines.isEmpty()) {
            items.moveToOrder(lines.stream().map(OrderItem::getId).toList(), target.getId());
        }
        Order emptied = orders.findById(source.getId()).orElseThrow();
        emptied.setStatus(OrderStatus.CANCELLED);
        emptied.setCancelReason("Gộp vào đơn " + targetCode);
        orders.saveAndFlush(emptied);

        notifyOrder(target.getId(), target);
        notifyOrder(source.getId(), emptied);
        if (fromTable != null && !fromTable.equals(toTable)) {
            publisher.publish(TableServiceImpl.TABLES_TOPIC, fromTable, "UPDATED");
        }
        return orderService.get(orderId);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse move(long orderId, MoveOrderRequest request) {
        Order order = lock(orderId);
        if (order.getStatus() == OrderStatus.COMPLETED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new AppException(ErrorCode.ORDER_LOCKED, order.getCode() + " đã kết thúc, không chuyển bàn");
        }
        if (order.getChannel() != OrderChannel.DINE_IN || order.getTable() == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Chỉ đơn tại chỗ mới chuyển bàn");
        }
        long from = order.getTable().getId();
        long to = request.getTableId();
        if (from == to) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Đơn đang ở bàn này");
        }
        CafeTable target = tables.findForUpdate(to).orElseThrow(() -> new NotFoundException("Không tìm thấy bàn"));
        if (!target.isActive()) {
            throw new AppException(ErrorCode.TABLE_UNAVAILABLE, "Bàn đã ngừng sử dụng");
        }
        if (target.isDirty() || orders.countByTableIdAndStatusNotIn(to,
                List.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED)) > 0) {
            throw new AppException(ErrorCode.TABLE_UNAVAILABLE, "Bàn " + target.getCode() + " chưa trống");
        }
        OffsetDateTime now = OffsetDateTime.now();
        if (reservations.blocksMove(to, now, now.plus(RESERVATION_GUARD))) {
            throw new AppException(ErrorCode.TABLE_UNAVAILABLE, "Bàn " + target.getCode() + " đã có khách hoặc sắp có đặt chỗ");
        }
        orders.moveTable(orderId, to);
        em.refresh(order);
        if (orders.countByTableIdAndStatusNotIn(from, List.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED)) == 0) {
            tables.markDirty(from);
        }
        publisher.publish(ORDERS_TOPIC, orderId, order.getStatus().name());
        publisher.publish(TableServiceImpl.TABLES_TOPIC, from, "UPDATED");
        publisher.publish(TableServiceImpl.TABLES_TOPIC, to, "UPDATED");
        return orderService.get(orderId);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse cancelItem(long orderId, long itemId, CancelRequest request) {
        Order order = lock(orderId);
        OrderItem item = items.findById(itemId).filter(i -> i.getOrder().getId().equals(order.getId()))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món trong đơn"));
        if (item.getKitchenStatus() == KitchenStatus.CANCELLED) {
            throw new AppException(ErrorCode.ORDER_INVALID_TRANSITION, "Món đã được hủy");
        }
        if (item.getDeductedAt() != null) {
            item.setCancelApprovedBy(approvals.consume(request.getApprovalToken(), CANCEL_PERMISSION,
                    "order-item:" + itemId));
        }
        item.setCancelReason(request.getReason().trim());
        item.setKitchenStatus(KitchenStatus.CANCELLED);
        em.flush();
        em.refresh(order);
        notifyOrder(orderId, order);
        return orderService.get(orderId);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse cancelOrder(long orderId, CancelRequest request) {
        Order order = lock(orderId);
        if (order.getStatus() == OrderStatus.COMPLETED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new AppException(ErrorCode.ORDER_INVALID_TRANSITION, order.getStatus() == OrderStatus.COMPLETED
                    ? "Không hủy được đơn đã hoàn thành" : "Đơn đã bị hủy trước đó");
        }
        if (items.existsByOrderIdAndDeductedAtIsNotNull(orderId)) {
            order.setCancelApprovedBy(approvals.consume(request.getApprovalToken(), CANCEL_PERMISSION,
                    "order:" + orderId));
        }
        order.setCancelReason(request.getReason().trim());
        order.setStatus(OrderStatus.CANCELLED);
        em.flush();
        em.refresh(order);
        notifyOrder(orderId, order);
        if (order.getTable() != null) {
            publisher.publish(TableServiceImpl.TABLES_TOPIC, order.getTable().getId(), "UPDATED");
        }
        return orderService.get(orderId);
    }

    private Order lock(long id) {
        return orders.findForUpdate(id).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
    }

    /** D10: đơn chưa thu đồng nào và đang ở một trong các trạng thái cho phép thì mới tách hoặc gộp được. */
    private void requireSplittable(Order order, String action, Set<OrderStatus> allowed) {
        boolean paid = order.getPaymentStatus() != PaymentStatus.UNPAID && order.getPaymentStatus() != PaymentStatus.FAILED
                || payments.hasMoney(order.getId());
        if (paid) {
            throw new AppException(ErrorCode.ORDER_LOCKED, order.getCode() + " đã thu tiền, không " + action);
        }
        if (!allowed.contains(order.getStatus())) {
            throw new AppException(ErrorCode.ORDER_LOCKED, order.getCode() + " đang ở trạng thái "
                    + order.getStatus() + ", không " + action);
        }
    }

    private static void requireNotStarted(OrderItem line) {
        if (line.getKitchenStatus() == KitchenStatus.CANCELLED) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Món đã hủy không chuyển được");
        }
        if (line.getDeductedAt() != null || line.getKitchenStatus() != KitchenStatus.QUEUED) {
            throw new AppException(ErrorCode.ORDER_LOCKED, "Món đã vào pha chế, không chuyển được");
        }
    }

    private Order openChild(Order parent) {
        Order child = new Order();
        child.setChannel(parent.getChannel());
        child.setSource(parent.getSource());
        child.setTable(parent.getTable());
        child.setParentOrderId(parent.getId());
        child.setCustomerId(parent.getCustomerId());
        child.setGuestName(parent.getGuestName());
        child.setGuestPhone(parent.getGuestPhone());
        child.setPickupAt(parent.getPickupAt());
        orders.saveAndFlush(child);
        em.refresh(child);
        return child;
    }

    private static OrderItem copyOf(OrderItem line, int quantity) {
        OrderItem copy = new OrderItem();
        copy.setVariantId(line.getVariantId());
        copy.setQuantity(quantity);
        copy.setNote(line.getNote());
        for (OrderItemOption option : line.getOptions()) {
            OrderItemOption cloned = new OrderItemOption();
            cloned.setItem(copy);
            cloned.setOptionValueId(option.getOptionValueId());
            copy.getOptions().add(cloned);
        }
        return copy;
    }

    private static Map<Long, Integer> wantedParts(SplitOrderRequest request) {
        Map<Long, Integer> wanted = new LinkedHashMap<>();
        for (Long id : request.getItemIds()) {
            if (wanted.containsKey(id)) {
                throw duplicate();
            }
            wanted.put(id, null);
        }
        for (SplitPartRequest part : request.getParts()) {
            if (wanted.containsKey(part.getItemId())) {
                throw duplicate();
            }
            wanted.put(part.getItemId(), part.getQuantity());
        }
        if (wanted.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Chọn món cần tách");
        }
        return wanted;
    }

    private static AppException duplicate() {
        return new AppException(ErrorCode.INVALID_INPUT, "Dòng món bị chọn trùng");
    }

    /** Đơn mang đi đổi trạng thái thì màn hình số gọi phải tải lại. */
    private void notifyOrder(long id, Order order) {
        publisher.publish(ORDERS_TOPIC, id, order.getStatus().name());
        publisher.publishQueue(order);
    }
}

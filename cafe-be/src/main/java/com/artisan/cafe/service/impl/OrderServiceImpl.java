package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.dto.request.AddOrderItemsRequest;
import com.artisan.cafe.dto.request.CreateOrderRequest;
import com.artisan.cafe.dto.request.OrderItemRequest;
import com.artisan.cafe.dto.request.UpdateOrderItemRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.OrderSummaryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.OrderMapper;
import com.artisan.cafe.model.CafeTable;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.repository.CafeTableRepository;
import com.artisan.cafe.repository.OrderCatalogReader;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderPaymentReader;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.OrderStatusHistoryRepository;
import com.artisan.cafe.service.OrderService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderServiceImpl implements OrderService {

    private static final String ORDERS_TOPIC = "/topic/staff/orders";
    private static final int MAX_PAGE_SIZE = 100;

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final OrderStatusHistoryRepository histories;
    private final CafeTableRepository tables;
    private final OrderCatalogReader catalog;
    private final OrderPaymentReader payments;
    private final OrderItemAssembler assembler;
    private final OrderWorkflow workflow;
    private final OrderMapper mapper;
    private final AfterCommitPublisher publisher;
    private final EntityManager em;

    @Override
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public void requireCreate() {
        // Chỉ để kiểm quyền.
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse create(CreateOrderRequest request) {
        CafeTable table = resolveTable(request);
        List<OrderItem> lines = assembler.build(request.getItems());

        Order order = new Order();
        order.setChannel(request.getChannel());
        order.setSource(OrderSource.POS);
        order.setTable(table);
        order.setCustomerId(request.getCustomerId());
        order.setGuestName(OrderItemAssembler.blankToNull(request.getGuestName()));
        order.setGuestPhone(OrderItemAssembler.blankToNull(request.getGuestPhone()));
        order.setNote(OrderItemAssembler.blankToNull(request.getNote()));
        orders.saveAndFlush(order);
        em.refresh(order);

        attach(order, lines);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return view(order, stockWarnings(order, request.getItems()));
    }

    @Override
    @PreAuthorize("hasAnyAuthority('ORDER_CREATE', 'KITCHEN_UPDATE')")
    public PageResponse<OrderSummaryResponse> list(OrderStatus status, OrderChannel channel, LocalDate date,
                                                   String keyword, int page, int size) {
        Specification<Order> filter = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (status != null) {
                all.add(cb.equal(root.get("status"), status));
            }
            if (channel != null) {
                all.add(cb.equal(root.get("channel"), channel));
            }
            if (date != null) {
                all.add(cb.equal(root.get("businessDate"), date));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT)
                        .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
                var table = root.join("table", JoinType.LEFT);
                all.add(cb.or(
                        cb.like(cb.lower(root.get("code")), pattern, '!'),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("guestName"), "")), pattern, '!'),
                        cb.like(cb.coalesce(root.<String>get("guestPhone"), ""), pattern, '!'),
                        cb.like(cb.lower(cb.coalesce(table.<String>get("code"), "")), pattern, '!')));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
        Page<Order> found = orders.findAll(filter, PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new PageResponse<>(found, mapper.toSummaries(found.getContent()));
    }

    @Override
    @PreAuthorize("hasAnyAuthority('ORDER_CREATE', 'KITCHEN_UPDATE')")
    public OrderResponse get(long id) {
        return view(orders.findWithTableById(id).orElseThrow(OrderServiceImpl::notFound), List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse addItems(long orderId, AddOrderItemsRequest request) {
        Order order = lock(orderId);
        if (isFinished(order) || order.getPaymentStatus() == PaymentStatus.PENDING
                || order.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw locked(order);
        }
        boolean followUp = order.getStatus() == OrderStatus.READY || order.getPaymentStatus() == PaymentStatus.PAID;
        if (followUp && order.getChannel() != OrderChannel.DINE_IN) {
            throw locked(order);
        }
        List<OrderItem> lines = assembler.build(request.getItems());
        Order target = order;
        if (followUp) {
            target = openFollowUp(order);
            publisher.publish(ORDERS_TOPIC, target.getId(), target.getStatus().name());
        }
        attach(target, lines);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return view(target, stockWarnings(target, request.getItems()));
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse updateItem(long orderId, long itemId, UpdateOrderItemRequest request) {
        if (request.getQuantity() == null && request.getNote() == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Chưa có thay đổi nào");
        }
        Order order = lockEditable(orderId);
        OrderItem item = findItem(order, itemId);
        if (request.getQuantity() != null) {
            item.setQuantity(request.getQuantity());
        }
        if (request.getNote() != null) {
            item.setNote(OrderItemAssembler.blankToNull(request.getNote()));
        }
        em.flush();
        em.refresh(item);
        em.refresh(order);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return view(order, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse removeItem(long orderId, long itemId) {
        Order order = lockEditable(orderId);
        OrderItem item = findItem(order, itemId);
        items.delete(item);
        em.flush();
        em.refresh(order);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return view(order, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse confirm(long orderId) {
        Order order = lock(orderId);
        workflow.confirm(order);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return view(order, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse complete(long orderId) {
        Order order = lock(orderId);
        workflow.complete(order);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return view(order, List.of());
    }

    private CafeTable resolveTable(CreateOrderRequest request) {
        if (request.getChannel() == OrderChannel.TAKEAWAY) {
            if (request.getTableId() != null) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Đơn mang đi không có bàn");
            }
            return null;
        }
        if (request.getTableId() == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Đơn tại chỗ cần chọn bàn");
        }
        CafeTable table = tables.findById(request.getTableId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy bàn"));
        if (!table.isActive()) {
            throw new AppException(ErrorCode.TABLE_UNAVAILABLE, "Bàn đã ngừng sử dụng");
        }
        return table;
    }

    private Order openFollowUp(Order parent) {
        Order next = new Order();
        next.setChannel(parent.getChannel());
        next.setSource(OrderSource.POS);
        next.setTable(parent.getTable());
        next.setParentOrderId(parent.getId());
        next.setCustomerId(parent.getCustomerId());
        next.setGuestName(parent.getGuestName());
        next.setGuestPhone(parent.getGuestPhone());
        orders.saveAndFlush(next);
        em.refresh(next);
        return next;
    }

    /** Ghi tất cả dòng món cùng lúc; lỗi bất kỳ làm hỏng cả giao dịch. */
    private void attach(Order order, List<OrderItem> lines) {
        lines.forEach(line -> line.setOrder(order));
        items.saveAllAndFlush(lines);
        lines.forEach(em::refresh);
        em.refresh(order);
    }

    private List<String> stockWarnings(Order order, List<OrderItemRequest> lines) {
        return catalog.productsOutOfStock(lines.stream().map(OrderItemRequest::getVariantId).distinct().toList(),
                order.getChannel().name());
    }

    private Order lock(long id) {
        return orders.findForUpdate(id).orElseThrow(OrderServiceImpl::notFound);
    }

    private Order lockEditable(long id) {
        Order order = lock(id);
        // READY chưa trả cũng khóa (D03); món đã PREPARING do trigger quyết định.
        if (isFinished(order) || order.getStatus() == OrderStatus.READY
                || order.getPaymentStatus() != PaymentStatus.UNPAID && order.getPaymentStatus() != PaymentStatus.FAILED) {
            throw locked(order);
        }
        return order;
    }

    private OrderItem findItem(Order order, long itemId) {
        return items.findById(itemId).filter(i -> i.getOrder().getId().equals(order.getId()))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món trong đơn"));
    }

    private static boolean isFinished(Order order) {
        return order.getStatus() == OrderStatus.COMPLETED || order.getStatus() == OrderStatus.CANCELLED;
    }

    private static AppException locked(Order order) {
        return new AppException(ErrorCode.ORDER_LOCKED, order.getCode() + " đã thanh toán hoặc kết thúc, không sửa món");
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Không tìm thấy đơn");
    }

    private OrderResponse view(Order order, List<String> warnings) {
        OrderResponse response = mapper.toResponse(order);
        response.setItems(mapper.toItems(items.findByOrder(order.getId())));
        response.setHistory(mapper.toHistories(histories.findByOrderIdOrderByIdAsc(order.getId())));
        response.setPayments(mapper.toPayments(payments.findByOrder(order.getId())));
        response.setWarnings(warnings);
        return response;
    }
}

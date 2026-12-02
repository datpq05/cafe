package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.configuration.PublicOrderRateLimiter;
import com.artisan.cafe.dto.request.OrderItemRequest;
import com.artisan.cafe.dto.request.OrderQuoteRequest;
import com.artisan.cafe.dto.request.PublicCreateOrderRequest;
import com.artisan.cafe.dto.request.PublicAddItemsRequest;
import com.artisan.cafe.dto.response.PublicOrderResponse;
import com.artisan.cafe.dto.response.OrderQuoteResponse;
import com.artisan.cafe.dto.response.PublicQueueResponse;
import com.artisan.cafe.dto.response.PublicTableResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.OrderMapper;
import com.artisan.cafe.model.CafeTable;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.repository.CafeTableRepository;
import com.artisan.cafe.repository.CustomerRepository;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.OrderStatusHistoryRepository;
import com.artisan.cafe.repository.PublicOrderReader;
import com.artisan.cafe.repository.SettingReader;
import com.artisan.cafe.service.OrderDiscountService;
import com.artisan.cafe.service.PublicOrderService;
import com.artisan.cafe.utils.DiscountCalculator.OrderLineInput;
import com.artisan.cafe.utils.CustomerCanvasRules;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicOrderServiceImpl implements PublicOrderService {

    private static final String ORDERS_TOPIC = "/topic/staff/orders";
    private static final int MAX_UNITS_PER_LINE = 20;

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final CafeTableRepository tables;
    private final CustomerRepository customers;
    private final PublicOrderReader reader;
    private final SettingReader settings;
    private final OrderItemAssembler assembler;
    private final OrderFollowUp followUp;
    private final OrderMapper mapper;
    private final AfterCommitPublisher publisher;
    private final PublicOrderRateLimiter limiter;
    private final OrderDiscountService discounts;
    private final EntityManager em;
    private final OrderStatusHistoryRepository history;

    @Override
    @PreAuthorize("!#request.pos or hasAuthority('ORDER_CREATE')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderQuoteResponse quote(OrderQuoteRequest request) {
        OrderChannel channel = request.getChannel();
        Long customerId = CurrentUser.customerId().orElse(null);
        if (request.isPos()) {
            customerId = request.getCustomerId();
            if (customerId != null && !customers.existsById(customerId)) {
                throw new NotFoundException("Không tìm thấy khách hàng");
            }
        } else {
            if (request.getCustomerId() != null) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Chỉ POS được chọn khách hàng");
            }
            requireChannelOpen(channel);
            if (request.getItems().size() > 20) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Tối đa 20 dòng món");
            }
            requirePublicQuantities(request.getItems());
        }

        List<OrderLineInput> lines = assembler.resolve(request.getItems(), channel);
        List<String> warnings = List.of();
        if (request.isPos()) {
            warnings = assembler.stockWarnings(request.getItems(), channel);
        } else {
            assembler.requireInStock(request.getItems(), channel);
        }
        long subtotal = lines.stream().mapToLong(OrderLineInput::lineTotal).sum();
        long promo = discounts.quotePromotion(request.getPromotionCode(), channel, customerId, lines);
        long points = request.getPoints() == null ? 0L
                : discounts.quotePoints(customerId, request.getPoints(), subtotal - promo);
        return new OrderQuoteResponse(mapper.toQuoteLines(lines), subtotal, promo, points,
                subtotal - promo - points, warnings);
    }

    @Override
    public PublicTableResponse table(UUID qrToken) {
        CafeTable table = activeTable(qrToken);
        return new PublicTableResponse(table.getCode(), reader.areaName(table.getId()));
    }

    @Override
    @Transactional
    public PublicOrderResponse create(PublicCreateOrderRequest request, String ip) {
        limit(ip, request.getItems());
        CafeTable table = resolveTable(request);
        OrderSource source = table == null ? OrderSource.WEB : OrderSource.QR;
        requireChannelOpen(request.getChannel());
        if (request.getPickupAt() != null) {
            if (request.getChannel() != OrderChannel.TAKEAWAY) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Giờ lấy món chỉ dùng cho đơn mang đi");
            }
            CustomerCanvasRules.validatePickup(request.getPickupAt(), OffsetDateTime.now(),
                    LocalTime.parse(settings.text("store.open_time")
                            .orElseThrow(() -> new AppException(ErrorCode.SETTING_MISSING, "Thiếu giờ mở cửa"))),
                    LocalTime.parse(settings.text("store.close_time")
                            .orElseThrow(() -> new AppException(ErrorCode.SETTING_MISSING, "Thiếu giờ đóng cửa"))));
        }

        List<OrderItem> lines = buildAvailable(request.getItems(), request.getChannel());

        Long customerId = CurrentUser.customerId().orElse(null);
        String guestPhone = OrderItemAssembler.blankToNull(request.getGuestPhone());
        if (customerId == null && guestPhone == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Vui lòng nhập số điện thoại");
        }

        Order order = new Order();
        order.setChannel(request.getChannel());
        order.setSource(source);
        order.setTable(table);
        order.setCustomerId(customerId);
        order.setGuestName(OrderItemAssembler.blankToNull(request.getGuestName()));
        order.setGuestPhone(guestPhone);
        order.setNote(OrderItemAssembler.blankToNull(request.getNote()));
        order.setPickupAt(request.getPickupAt());
        order.setCupName(OrderItemAssembler.blankToNull(request.getCupName()));
        orders.saveAndFlush(order);
        em.refresh(order);

        followUp.attach(order, lines);
        discounts.applyCheckoutDiscounts(order, request.getPromotionCode(), request.getPoints());

        if (request.getExpectedTotal() != null && request.getExpectedTotal() != order.getTotal()) {
            throw new AppException(ErrorCode.PRICE_CHANGED,
                    "Giá đã thay đổi, tổng mới là " + order.getTotal() + " đồng");
        }
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return view(order);
    }

    @Override
    public PublicOrderResponse track(UUID guestToken) {
        return view(orders.findWithTableByGuestToken(guestToken)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn")));
    }

    /**
     * Chỉ kiểm token còn hiệu lực (token cũ đã bị thay khi đổi khách sẽ không tìm thấy).
     * KHÔNG khóa dòng: hàm chạy trong transaction ngoài của IdempotencyService, còn tạo giao dịch
     * cổng thanh toán khóa cùng đơn trong REQUIRES_NEW — khóa ở đây sẽ tự chặn chính mình.
     */
    @Override
    @Transactional
    public void requireGuestToken(UUID guestToken) {
        orders.findWithTableByGuestToken(guestToken)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
    }

    @Override
    @Transactional
    public PublicOrderResponse addItems(UUID guestToken, PublicAddItemsRequest request, String ip) {
        limit(ip, request.getItems());
        Order order = orders.findForUpdateByGuestToken(guestToken)
                .filter(o -> o.getSource() == OrderSource.QR)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        requireChannelOpen(order.getChannel());
        Order target = followUp.addTo(order, OrderSource.QR, () -> buildAvailable(request.getItems(), order.getChannel()));
        discounts.refreshRulePromotions(target.getId());
        em.refresh(target);
        return view(target);
    }

    @Override
    public PublicQueueResponse queue() {
        return reader.queue();
    }

    /** Đếm cả request lỗi để khách không dò được mã; chỉ đúng với một máy chủ. */
    private void limit(String ip, List<OrderItemRequest> lines) {
        if (!limiter.tryAcquire(ip)) {
            throw new AppException(ErrorCode.TOO_MANY_REQUESTS, "Bạn đặt quá nhiều đơn, vui lòng thử lại sau ít phút");
        }
        requirePublicQuantities(lines);
    }

    private static void requirePublicQuantities(List<OrderItemRequest> lines) {
        for (OrderItemRequest line : lines) {
            if (line.getQuantity() > MAX_UNITS_PER_LINE) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Mỗi dòng món tối đa " + MAX_UNITS_PER_LINE + " phần");
            }
        }
    }

    /** D05: web và QR từ chối món thiếu nguyên liệu. */
    private List<OrderItem> buildAvailable(List<OrderItemRequest> requested, OrderChannel channel) {
        List<OrderItem> lines = assembler.build(requested, channel);
        assembler.requireInStock(requested, channel);
        return lines;
    }

    private CafeTable resolveTable(PublicCreateOrderRequest request) {
        if (request.getQrToken() == null) {
            if (request.getChannel() != OrderChannel.TAKEAWAY) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Đặt tại bàn cần quét mã QR của bàn");
            }
            return null;
        }
        if (request.getChannel() != OrderChannel.DINE_IN) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Mã QR chỉ dùng để đặt tại bàn");
        }
        return activeTable(request.getQrToken());
    }

    private CafeTable activeTable(UUID qrToken) {
        CafeTable table = tables.findByQrToken(qrToken).orElseThrow(() -> new NotFoundException("Không tìm thấy bàn"));
        if (!table.isActive()) {
            throw new NotFoundException("Không tìm thấy bàn");
        }
        return table;
    }

    private void requireChannelOpen(OrderChannel channel) {
        String key = channel == OrderChannel.DINE_IN ? "order.allow_dine_in" : "order.allow_takeaway";
        if (!settings.bool(key, true)) {
            throw new AppException(ErrorCode.CHANNEL_CLOSED, "Quán đang tạm ngưng nhận đơn kênh này");
        }
    }

    private PublicOrderResponse view(Order order) {
        PublicOrderResponse response = mapper.toPublic(order);
        response.setItems(mapper.toPublicItems(items.findByOrder(order.getId())));
        boolean waiting = order.getStatus() == OrderStatus.PENDING
                || order.getStatus() == OrderStatus.CONFIRMED || order.getStatus() == OrderStatus.PREPARING;
        response.setOrdersAhead(waiting ? reader.ordersAhead(order.getId(), order.getBusinessDate()) : 0);
        long prepMinutes = settings.longValue("order.prep_minutes")
                .filter(v -> v > 0).orElseThrow(() -> new AppException(ErrorCode.SETTING_MISSING, "Thiếu thời gian pha"));
        response.setEstimatedWaitMinutes(Math.multiplyExact(response.getOrdersAhead(), prepMinutes));
        long perPoint = settings.longValue("loyalty.vnd_per_point")
                .orElseThrow(() -> new AppException(ErrorCode.SETTING_MISSING, "Thiếu quy tắc tích điểm"));
        response.setEstimatedPoints(order.getStatus() == OrderStatus.CANCELLED || order.getCustomerId() == null ? 0
                : CustomerCanvasRules.estimatedPoints(order.getTotal(), perPoint));
        response.setTimeline(mapper.toTrackingSteps(history.findByOrderIdOrderByIdAsc(order.getId())));
        return response;
    }
}

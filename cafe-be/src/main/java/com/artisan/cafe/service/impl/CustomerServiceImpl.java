package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.dto.request.CustomerPasswordChangeRequest;
import com.artisan.cafe.dto.request.CustomerProfileUpdateRequest;
import com.artisan.cafe.dto.request.OrderItemRequest;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.CustomerMapper;
import com.artisan.cafe.mapper.OrderMapper;
import com.artisan.cafe.model.Customer;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.model.OrderItemOption;
import com.artisan.cafe.repository.CustomerRepository;
import com.artisan.cafe.repository.CustomerNotificationReader;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.OtpAttempts;
import com.artisan.cafe.service.CustomerService;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final OtpAttempts otpAttempts;
    private final CustomerMapper customerMapper;
    private final OrderMapper orderMapper;
    private final OrderItemAssembler assembler;
    private final OrderFollowUp followUp;
    private final PasswordEncoder encoder;
    private final JdbcClient jdbc;
    private final EntityManager em;
    private final CustomerNotificationReader notificationReader;

    @Override
    public CustomerProfileResponse me(long customerId) {
        Customer c = customers.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        CustomerProfileResponse profile = customerMapper.toProfile(c);
        profile.setUnreadNotificationCount(notificationReader.unreadCount(customerId));
        otpAttempts.enrichProfileTier(profile);
        return profile;
    }

    @Override
    @Transactional
    public CustomerProfileResponse updateMe(long customerId, CustomerProfileUpdateRequest request) {
        Customer c = customers.findForUpdate(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        c.setFullName(request.getFullName().trim());
        c.setPhone(blankToNull(request.getPhone()) != null ? blankToNull(request.getPhone()) : c.getPhone());
        c.setEmail(blankToNull(request.getEmail()));
        c.setAvatarUrl(blankToNull(request.getAvatarUrl()));
        c.setBirthday(request.getBirthday());
        c.setAddress(blankToNull(request.getAddress()));
        c.setTaxCode(blankToNull(request.getTaxCode()));
        c.setCompanyName(blankToNull(request.getCompanyName()));
        if (request.getInvoiceEmail() != null) {
            c.setInvoiceEmail(blankToNull(request.getInvoiceEmail()));
        }
        customers.saveAndFlush(c);
        CustomerProfileResponse profile = customerMapper.toProfile(c);
        profile.setUnreadNotificationCount(notificationReader.unreadCount(customerId));
        otpAttempts.enrichProfileTier(profile);
        return profile;
    }

    @Override
    @Transactional
    public void changePassword(long customerId, CustomerPasswordChangeRequest request) {
        Customer c = customers.findForUpdate(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        if (c.getPasswordHash() != null) {
            if (request.getCurrentPassword() == null
                    || !encoder.matches(request.getCurrentPassword(), c.getPasswordHash())) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Mật khẩu hiện tại không đúng");
            }
        }
        c.setPasswordHash(encoder.encode(request.getNewPassword()));
        c.setPasswordChangedAt(OffsetDateTime.now());
        customers.saveAndFlush(c);
    }

    @Override
    public List<OrderResponse> myOrders(long customerId) {
        Customer c = customers.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        return orders.findAllForCustomer(customerId, blankToNull(c.getPhone())).stream()
                .map(this::toOrderResponse).toList();
    }

    @Override
    public OrderResponse myOrder(long customerId, long orderId) {
        Customer c = customers.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        Order o = orders.findWithTableByIdForCustomer(orderId, customerId, blankToNull(c.getPhone()))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
        return toOrderResponse(o);
    }

    @Override
    @Transactional
    public void claimPendingOrdersByPhone(long customerId, String phone) {
        String normalized = blankToNull(phone);
        if (normalized == null) {
            return;
        }
        Customer c = customers.findById(customerId).orElse(null);
        if (c == null) {
            return;
        }
        for (Order order : orders.lockClaimableGuestOrdersByPhone(normalized)) {
            order.setCustomerId(customerId);
            orders.saveAndFlush(order);
            applyTierDiscountIfEligible(order.getId(), c.getTotalSpent());
        }
    }

    @Override
    @Transactional
    public OrderResponse claimOrder(long customerId, UUID guestToken) {
        Order order = orders.findForUpdateByGuestToken(guestToken)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
        if (order.getCustomerId() != null
                || order.getPaymentStatus() != PaymentStatus.UNPAID
                || order.getStatus() == OrderStatus.COMPLETED
                || order.getStatus() == OrderStatus.CANCELLED) {
            throw new AppException(ErrorCode.ORDER_LOCKED, "Đơn đã có khách hoặc đã thanh toán, không thể nhận");
        }
        Customer c = customers.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        order.setCustomerId(customerId);
        orders.saveAndFlush(order);
        applyTierDiscountIfEligible(order.getId(), c.getTotalSpent());
        em.refresh(order);
        return toOrderResponse(order);
    }

    @Override
    @Transactional
    public OrderResponse reorder(long customerId, long orderId) {
        Customer sourceCustomer = customers.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        Order sourceOrder = orders.findWithTableByIdForCustomer(orderId, customerId, blankToNull(sourceCustomer.getPhone()))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
        List<OrderItem> sourceItems = items.findByOrder(sourceOrder.getId()).stream()
                .filter(i -> !"CANCELLED".equals(i.getKitchenStatus().name()))
                .toList();
        if (sourceItems.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Đơn cũ không có món để đặt lại");
        }
        List<OrderItemRequest> requests = new ArrayList<>();
        for (OrderItem src : sourceItems) {
            OrderItemRequest req = new OrderItemRequest();
            req.setVariantId(src.getVariantId());
            req.setQuantity(src.getQuantity());
            req.setNote(src.getNote());
            req.setOptionValueIds(src.getOptions().stream().map(OrderItemOption::getOptionValueId).toList());
            requests.add(req);
        }
        List<OrderItem> newLines = assembler.build(requests, OrderChannel.TAKEAWAY);

        Order newOrder = new Order();
        newOrder.setChannel(OrderChannel.TAKEAWAY);
        newOrder.setSource(OrderSource.WEB);
        newOrder.setCustomerId(customerId);
        orders.saveAndFlush(newOrder);
        em.refresh(newOrder);
        followUp.attach(newOrder, newLines);

        Customer c = customers.findById(customerId).orElseThrow();
        applyTierDiscountIfEligible(newOrder.getId(), c.getTotalSpent());
        em.refresh(newOrder);
        return toOrderResponse(newOrder);
    }

    private void applyTierDiscountIfEligible(long orderId, long totalSpent) {
        var tier = otpAttempts.tierForSpent(totalSpent);
        if (tier.discountPercent() <= 0) {
            return;
        }
        boolean hasNonStackable = jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM order_discounts d
                            JOIN promotions p ON p.id = d.promotion_id
                            WHERE d.order_id = :orderId AND NOT p.stackable
                        )""")
                .param("orderId", orderId).query(Boolean.class).single();
        boolean hasTier = jdbc.sql("SELECT EXISTS (SELECT 1 FROM order_discounts WHERE order_id = :orderId AND kind = 'TIER')")
                .param("orderId", orderId).query(Boolean.class).single();
        if (!hasNonStackable && !hasTier) {
            jdbc.sql("INSERT INTO order_discounts (order_id, kind) VALUES (:orderId, 'TIER')")
                    .param("orderId", orderId).update();
        }
    }

    private OrderResponse toOrderResponse(Order order) {
        OrderResponse res = orderMapper.toResponse(order);
        res.setGuestToken(order.getGuestToken());
        res.setItems(orderMapper.toItems(items.findByOrder(order.getId())));
        return res;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

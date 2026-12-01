package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.DiscountKind;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.PaymentMethod;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.CreatePaymentRequest;
import com.artisan.cafe.dto.request.CreateVnpayRequest;
import com.artisan.cafe.dto.request.ManualDiscountRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.PaymentResponse;
import com.artisan.cafe.dto.response.VnpayCreateResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.PaymentMapper;
import com.artisan.cafe.model.CashShift;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderDiscount;
import com.artisan.cafe.model.Payment;
import com.artisan.cafe.repository.CashShiftRepository;
import com.artisan.cafe.repository.OrderDiscountRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.PaymentRefundRepository;
import com.artisan.cafe.repository.PaymentRepository;
import com.artisan.cafe.repository.SettingReader;
import com.artisan.cafe.service.ApprovalService;
import com.artisan.cafe.service.GatewayResultService;
import com.artisan.cafe.service.OrderService;
import com.artisan.cafe.service.PaymentGateway;
import com.artisan.cafe.service.PaymentGateway.CreateUrlCommand;
import com.artisan.cafe.service.PaymentGateway.GatewayQueryResult;
import com.artisan.cafe.service.PaymentGateway.QueryCommand;
import com.artisan.cafe.service.PaymentService;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentServiceImpl implements PaymentService {

    private static final String PAYMENTS_TOPIC = "/topic/staff/payments";
    private static final String ORDERS_TOPIC = "/topic/staff/orders";
    private static final String DISCOUNT_PERMISSION = "ORDER_DISCOUNT";
    private static final int DEFAULT_VNPAY_EXPIRE_MINUTES = 15;
    private static final List<PaymentStatus> COMMITTED_STATUSES = List.of(
            PaymentStatus.PENDING, PaymentStatus.PAID, PaymentStatus.REFUNDED);

    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final PaymentRefundRepository refunds;
    private final OrderDiscountRepository discounts;
    private final CashShiftRepository shifts;
    private final NotificationWriter notifications;
    private final SettingReader settings;
    private final PaymentGateway gateway;
    private final GatewayResultService gatewayResults;
    private final ApprovalService approvals;
    private final OrderService orderService;
    private final PaymentMapper mapper;
    private final AfterCommitPublisher publisher;
    private final EntityManager em;

    @Override
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public void requirePayment() {
        // Chỉ để kiểm quyền trước Idempotency.
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public PaymentResponse collect(long orderId, CreatePaymentRequest request) {
        long employeeId = CurrentUser.employeeId().orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
        if (request.getMethod() == PaymentMethod.BANK_QR) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Thanh toán QR dùng API VNPAY");
        }
        Order order = orders.findForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));

        Long shiftId = null;
        if (request.getMethod() == PaymentMethod.CASH) {
            String register = CashShiftServiceImpl.normalizeRegister(request.getRegister());
            CashShift shift = shifts.findOpenForUpdate(register)
                    .orElseThrow(() -> new AppException(ErrorCode.CASH_SHIFT_CLOSED, "Chưa có ca két đang mở"));
            shiftId = shift.getId();
            if (request.getTendered() == null || request.getTendered() < request.getAmount()) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Tiền khách đưa phải lớn hơn hoặc bằng số tiền thu");
            }
        } else if (request.getTendered() != null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Chỉ thanh toán tiền mặt mới nhập tiền khách đưa");
        }

        Payment payment = new Payment();
        payment.setOrderId(order.getId());
        payment.setMethod(request.getMethod());
        payment.setAmount(request.getAmount());
        payment.setTendered(request.getTendered());
        payment.setCashShiftId(shiftId);
        payment.setReceivedBy(employeeId);
        payment.setStatus(PaymentStatus.PAID);
        payments.saveAndFlush(payment);

        em.refresh(payment);
        em.refresh(order);

        notifications.onPaymentPaid(order, payment.getAmount());
        publisher.publish(PAYMENTS_TOPIC, payment.getId(), payment.getStatus().name());
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());

        return toResponse(payment, order);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public VnpayCreateResponse createPosVnpay(long orderId, CreateVnpayRequest request, String clientIp) {
        long employeeId = CurrentUser.employeeId().orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
        if (!gateway.isConfigured()) {
            throw new AppException(ErrorCode.VNPAY_NOT_CONFIGURED, "Chưa cấu hình cổng thanh toán VNPAY");
        }
        Order order = orders.findForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        Long requested = request == null ? null : request.getAmount();
        return initVnpay(order, requested, employeeId, clientIp);
    }

    @Override
    @Transactional
    public VnpayCreateResponse createPublicVnpay(UUID guestToken, String clientIp) {
        if (!gateway.isConfigured()) {
            throw new AppException(ErrorCode.VNPAY_NOT_CONFIGURED, "Chưa cấu hình cổng thanh toán VNPAY");
        }
        Order order = orders.findForUpdateByGuestToken(guestToken)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        return initVnpay(order, null, null, clientIp);
    }

    /** Hủy giao dịch VNPAY đang chờ: tra cứu cổng ngoài transaction trước khi chuyển FAILED. */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public PaymentResponse cancelPending(long paymentId, String clientIp) {
        Payment existing = payments.findById(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        if (existing.getProvider() != PaymentProvider.VNPAY || existing.getStatus() != PaymentStatus.PENDING) {
            throw new AppException(ErrorCode.PAYMENT_NOT_PENDING, "Chỉ hủy được giao dịch VNPAY đang chờ");
        }
        var meta = gatewayResults.findPaymentMetadata(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        GatewayQueryResult queried = gateway.queryTransaction(new QueryCommand(
                UUID.randomUUID().toString().replace("-", ""),
                meta.getTxnRef(),
                meta.getCreatedAt(),
                clientIp,
                "Tra cuu huy giao dich don " + meta.getOrderCode()));
        gatewayResults.applyQueryResult(GatewayEventKind.QUERY, meta.getTxnRef(), queried, Map.of());

        Payment updated = payments.findById(paymentId).orElseThrow();
        Order order = orders.findById(updated.getOrderId()).orElseThrow();
        return toResponse(updated, order);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public OrderResponse addManualDiscount(long orderId, ManualDiscountRequest request) {
        Order order = orders.findForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        long approverId = approvals.consume(request.getApprovalToken(), DISCOUNT_PERMISSION, "order:" + orderId);
        if (request.getAmount() > order.getSubtotal()) {
            throw new AppException(ErrorCode.DISCOUNT_INVALID, "Số tiền giảm vượt quá tổng món");
        }
        if (discounts.existsByOrderIdAndKind(orderId, DiscountKind.MANUAL)) {
            discounts.deleteByOrderIdAndKind(orderId, DiscountKind.MANUAL);
            em.flush();
        }
        OrderDiscount discount = new OrderDiscount();
        discount.setOrderId(orderId);
        discount.setKind(DiscountKind.MANUAL);
        discount.setAmount(request.getAmount());
        discount.setReason(request.getReason().trim());
        discount.setApprovedBy(approverId);
        discounts.saveAndFlush(discount);

        em.refresh(order);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return orderService.get(orderId);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public OrderResponse removeManualDiscount(long orderId) {
        Order order = orders.findForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        long removed = discounts.deleteByOrderIdAndKind(orderId, DiscountKind.MANUAL);
        if (removed == 0) {
            throw new NotFoundException("Đơn chưa có giảm giá tay");
        }
        em.flush();
        em.refresh(order);
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return orderService.get(orderId);
    }

    private VnpayCreateResponse initVnpay(Order order, Long requestedAmount, Long employeeId, String clientIp) {
        long committed = payments.sumAmountByOrderIdAndStatusIn(order.getId(), COMMITTED_STATUSES);
        long remaining = order.getTotal() - committed;
        long amount = requestedAmount != null ? requestedAmount : remaining;
        if (amount <= 0) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Đơn không còn số tiền cần thu");
        }
        int expireMinutes = Math.max(1, settings.integer("payment.vnpay_expire_minutes", DEFAULT_VNPAY_EXPIRE_MINUTES));
        String txnRef = order.getCode() + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        Payment payment = new Payment();
        payment.setOrderId(order.getId());
        payment.setMethod(PaymentMethod.BANK_QR);
        payment.setAmount(amount);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setProvider(PaymentProvider.VNPAY);
        payment.setProviderTxnRef(txnRef);
        payment.setReceivedBy(employeeId);
        payment.setExpiresAt(OffsetDateTime.now().plusMinutes(expireMinutes));
        payments.saveAndFlush(payment);

        em.refresh(payment);
        em.refresh(order);

        String url = gateway.createPaymentUrl(new CreateUrlCommand(
                txnRef,
                amount,
                "Thanh toan don " + order.getCode(),
                clientIp,
                payment.getCreatedAt(),
                payment.getExpiresAt()));

        publisher.publish(PAYMENTS_TOPIC, payment.getId(), payment.getStatus().name());
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());

        return new VnpayCreateResponse(
                payment.getId(),
                order.getId(),
                order.getCode(),
                txnRef,
                amount,
                url,
                payment.getExpiresAt());
    }

    private PaymentResponse toResponse(Payment payment, Order order) {
        PaymentResponse response = mapper.toResponse(payment);
        response.setOrderStatus(order.getStatus());
        response.setOrderPaymentStatus(order.getPaymentStatus());
        response.setRefunds(mapper.toRefundResponses(refunds.findByPaymentIdOrderByIdAsc(payment.getId())));
        return response;
    }
}

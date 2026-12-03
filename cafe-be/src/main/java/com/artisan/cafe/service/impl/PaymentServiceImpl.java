package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.DiscountKind;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentMethod;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.CreatePaymentRequest;
import com.artisan.cafe.dto.request.CreateVnpayRequest;
import com.artisan.cafe.dto.request.ManualDiscountRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.PaymentGatewayInfoResponse;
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
import com.artisan.cafe.service.PaymentGateway.CreateGatewayResult;
import com.artisan.cafe.service.PaymentGateway.CreateUrlCommand;
import com.artisan.cafe.service.PaymentGateway.GatewayQueryResult;
import com.artisan.cafe.service.PaymentGateway.QueryCommand;
import com.artisan.cafe.service.PaymentService;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@Transactional(readOnly = true)
public class PaymentServiceImpl implements PaymentService {

    private static final String PAYMENTS_TOPIC = "/topic/staff/payments";
    private static final String ORDERS_TOPIC = "/topic/staff/orders";
    private static final String DISCOUNT_PERMISSION = "ORDER_DISCOUNT";
    private static final int DEFAULT_EXPIRE_MINUTES = 15;
    private static final List<PaymentStatus> COMMITTED_STATUSES = List.of(
            PaymentStatus.PENDING, PaymentStatus.PAID, PaymentStatus.REFUNDED);

    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final PaymentRefundRepository refunds;
    private final OrderDiscountRepository discounts;
    private final CashShiftRepository shifts;
    private final NotificationWriter notifications;
    private final SettingReader settings;
    private final AppProperties props;
    private final PaymentGatewayRegistry registry;
    private final GatewayResultService gatewayResults;
    private final ApprovalService approvals;
    private final OrderService orderService;
    private final PaymentMapper mapper;
    private final AfterCommitPublisher publisher;
    private final EntityManager em;
    private final TransactionTemplate txNew;

    public PaymentServiceImpl(OrderRepository orders, PaymentRepository payments, PaymentRefundRepository refunds,
                              OrderDiscountRepository discounts, CashShiftRepository shifts,
                              NotificationWriter notifications, SettingReader settings, AppProperties props,
                              PaymentGatewayRegistry registry, GatewayResultService gatewayResults,
                              ApprovalService approvals, OrderService orderService, PaymentMapper mapper,
                              AfterCommitPublisher publisher, EntityManager em, PlatformTransactionManager txManager) {
        this.orders = orders;
        this.payments = payments;
        this.refunds = refunds;
        this.discounts = discounts;
        this.shifts = shifts;
        this.notifications = notifications;
        this.settings = settings;
        this.props = props;
        this.registry = registry;
        this.gatewayResults = gatewayResults;
        this.approvals = approvals;
        this.orderService = orderService;
        this.mapper = mapper;
        this.publisher = publisher;
        this.em = em;
        this.txNew = new TransactionTemplate(txManager);
        this.txNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public void requirePayment() {
        // Chỉ để kiểm quyền trước Idempotency.
    }

    @Override
    public List<PaymentGatewayInfoResponse> availableGateways() {
        return registry.availableInfos();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public PaymentResponse collect(long orderId, CreatePaymentRequest request) {
        long employeeId = CurrentUser.employeeId().orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
        if (request.getMethod() == PaymentMethod.BANK_QR) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Thanh toán QR dùng API cổng thanh toán");
        }
        Order order = orders.findForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        boolean wasPending = order.getStatus() == OrderStatus.PENDING;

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

        if (wasPending && order.getStatus() == OrderStatus.CONFIRMED) {
            notifications.onOrderStatus(order);
            publisher.publishQueue(order);
        }
        notifications.onPaymentPaid(order, payment.getAmount());
        publisher.publish(PAYMENTS_TOPIC, payment.getId(), payment.getStatus().name());
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());

        return toResponse(payment, order);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public VnpayCreateResponse createPosVnpay(long orderId, CreateVnpayRequest request, String clientIp) {
        return createPosGateway(orderId, request, PaymentProvider.VNPAY, clientIp);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public VnpayCreateResponse createPublicVnpay(UUID guestToken, String clientIp) {
        return createPublicGateway(guestToken, PaymentProvider.VNPAY, clientIp);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public VnpayCreateResponse createPosMomo(long orderId, CreateVnpayRequest request, String clientIp) {
        return createPosGateway(orderId, request, PaymentProvider.MOMO, clientIp);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public VnpayCreateResponse createPublicMomo(UUID guestToken, String clientIp) {
        return createPublicGateway(guestToken, PaymentProvider.MOMO, clientIp);
    }

    /** Hủy giao dịch cổng đang chờ (VNPAY hoặc MoMo): tra cứu cổng ngoài transaction trước khi chuyển FAILED. */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public PaymentResponse cancelPending(long paymentId, String clientIp) {
        Payment existing = payments.findById(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        if (existing.getProvider() == null || existing.getStatus() != PaymentStatus.PENDING) {
            throw new AppException(ErrorCode.PAYMENT_NOT_PENDING, "Chỉ hủy được giao dịch cổng đang chờ");
        }
        var meta = gatewayResults.findPaymentMetadata(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        PaymentGateway gw = registry.get(meta.getProvider());
        GatewayQueryResult queried = gw.queryTransaction(new QueryCommand(
                UUID.randomUUID().toString().replace("-", ""),
                meta.getTxnRef(),
                meta.getCreatedAt(),
                clientIp,
                "Tra cuu huy giao dich don " + meta.getOrderCode()));
        gatewayResults.applyQueryResult(meta.getProvider(), GatewayEventKind.QUERY, meta.getTxnRef(), queried, Map.of());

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
        long approverId = com.artisan.cafe.configuration.CurrentUser.requirePermission(DISCOUNT_PERMISSION);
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
        com.artisan.cafe.configuration.CurrentUser.requirePermission(DISCOUNT_PERMISSION);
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

    private VnpayCreateResponse createPosGateway(long orderId, CreateVnpayRequest request,
                                               PaymentProvider provider, String clientIp) {
        long employeeId = CurrentUser.employeeId().orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
        requireConfigured(provider);
        orders.findById(orderId).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        Long requested = request == null ? null : request.getAmount();
        return initGateway(orderId, requested, employeeId, provider, clientIp);
    }

    private VnpayCreateResponse createPublicGateway(UUID guestToken, PaymentProvider provider, String clientIp) {
        requireConfigured(provider);
        Order order = orders.findWithTableByGuestToken(guestToken)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        return initGateway(order.getId(), null, null, provider, clientIp);
    }

    private PaymentGateway requireConfigured(PaymentProvider provider) {
        PaymentGateway gateway = registry.get(provider);
        if (!gateway.isConfigured()) {
            ErrorCode code = provider == PaymentProvider.MOMO
                    ? ErrorCode.MOMO_NOT_CONFIGURED
                    : ErrorCode.VNPAY_NOT_CONFIGURED;
            throw new AppException(code, "Chưa cấu hình cổng thanh toán " + gateway.displayName());
        }
        return gateway;
    }

    private VnpayCreateResponse initGateway(long orderId, Long requestedAmount, Long employeeId,
                                            PaymentProvider provider, String clientIp) {
        PaymentGateway gateway = requireConfigured(provider);
        resolveExistingPending(orderId, clientIp);

        PendingInit created;
        try {
            created = txNew.execute(status -> persistPendingPayment(orderId, requestedAmount, employeeId, gateway));
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(ErrorCode.PAYMENT_NOT_PENDING,
                    "Đơn đang có giao dịch cổng chờ thanh toán");
        }

        // Gọi API tạo liên kết ngoài transaction database (FR-012); nếu lỗi phải hủy bản ghi PENDING vừa tạo.
        CreateGatewayResult result;
        try {
            result = gateway.createPayment(new CreateUrlCommand(
                    created.txnRef(),
                    created.amount(),
                    "Thanh toan don " + created.orderCode(),
                    clientIp,
                    created.createdAt(),
                    created.expiresAt()));
        } catch (RuntimeException ex) {
            markPendingCreationFailed(created.paymentId());
            throw ex;
        }

        return new VnpayCreateResponse(
                created.paymentId(),
                created.orderId(),
                created.orderCode(),
                created.txnRef(),
                created.amount(),
                result.getPayUrl(),
                created.expiresAt(),
                provider,
                result.getQrCodeUrl(),
                result.getDeeplink());
    }

    private void resolveExistingPending(long orderId, String clientIp) {
        var pendingOpt = payments.findPendingGatewayByOrderId(orderId);
        if (pendingOpt.isEmpty()) {
            return;
        }
        Payment pending = pendingOpt.get();
        PaymentGateway existingGw = registry.get(pending.getProvider());
        String unresolved = "Giao dịch " + existingGw.displayName()
                + " trước của đơn chưa xác định được kết quả. Vui lòng thử lại sau ít phút.";
        if (!existingGw.isConfigured()) {
            throw new AppException(ErrorCode.PAYMENT_NOT_PENDING, unresolved);
        }
        Order order = orders.findById(orderId).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        GatewayQueryResult queried;
        try {
            queried = existingGw.queryTransaction(new QueryCommand(
                    UUID.randomUUID().toString().replace("-", ""),
                    pending.getProviderTxnRef(),
                    pending.getCreatedAt(),
                    clientIp,
                    "Tra cuu giao dich cho don " + order.getCode()));
        } catch (RuntimeException ex) {
            gatewayResults.recordQueryUncertain(pending.getProvider(), GatewayEventKind.QUERY,
                    pending.getProviderTxnRef(), pending.getId());
            throw new AppException(ErrorCode.PAYMENT_NOT_PENDING, unresolved);
        }
        String outcome = gatewayResults.applyQueryResult(
                pending.getProvider(), GatewayEventKind.QUERY, pending.getProviderTxnRef(), queried, Map.of());
        if ("PAID".equals(outcome)) {
            throw new AppException(ErrorCode.INVALID_INPUT,
                    "Đơn đã được thanh toán qua " + existingGw.displayName());
        }
        if (!"FAILED".equals(outcome)) {
            throw new AppException(ErrorCode.PAYMENT_NOT_PENDING, unresolved);
        }
    }

    private PendingInit persistPendingPayment(long orderId, Long requestedAmount, Long employeeId,
                                              PaymentGateway gateway) {
        Order order = orders.findForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new AppException(ErrorCode.ORDER_LOCKED, "Không thu tiền đơn đã hủy");
        }
        long committed = payments.sumAmountByOrderIdAndStatusIn(order.getId(), COMMITTED_STATUSES);
        long remaining = order.getTotal() - committed;
        long amount = requestedAmount != null ? requestedAmount : remaining;
        if (amount <= 0) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Đơn không còn số tiền cần thu");
        }
        if (amount < gateway.minAmountVnd() || amount > gateway.maxAmountVnd()) {
            throw new AppException(ErrorCode.GATEWAY_AMOUNT_OUT_OF_RANGE,
                    "Số tiền qua " + gateway.displayName() + " phải từ "
                            + gateway.minAmountVnd() + "đ đến " + gateway.maxAmountVnd() + "đ");
        }
        int expireMinutes = gateway.provider() == PaymentProvider.MOMO
                ? Math.max(1, settings.integer("payment.momo_expire_minutes", props.getMomo().getExpireMinutes()))
                : Math.max(1, settings.integer("payment.vnpay_expire_minutes", DEFAULT_EXPIRE_MINUTES));
        String prefix = gateway.provider() == PaymentProvider.MOMO ? "MM-" : "";
        String txnRef = prefix + order.getCode() + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        Payment payment = new Payment();
        payment.setOrderId(order.getId());
        payment.setMethod(PaymentMethod.BANK_QR);
        payment.setAmount(amount);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setProvider(gateway.provider());
        payment.setProviderTxnRef(txnRef);
        payment.setReceivedBy(employeeId);
        payment.setExpiresAt(OffsetDateTime.now().plusMinutes(expireMinutes));
        payments.saveAndFlush(payment);

        em.refresh(payment);
        em.refresh(order);

        publisher.publish(PAYMENTS_TOPIC, payment.getId(), payment.getStatus().name());
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());

        return new PendingInit(payment.getId(), order.getId(), order.getCode(), txnRef,
                amount, payment.getCreatedAt(), payment.getExpiresAt());
    }

    private void markPendingCreationFailed(long paymentId) {
        txNew.executeWithoutResult(status -> {
            Payment payment = payments.findForUpdate(paymentId).orElse(null);
            if (payment == null || payment.getStatus() != PaymentStatus.PENDING) {
                return;
            }
            Order order = orders.findForUpdate(payment.getOrderId()).orElse(null);
            payment.setStatus(PaymentStatus.FAILED);
            payments.saveAndFlush(payment);
            if (order != null) {
                em.refresh(order);
                publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
            }
            publisher.publish(PAYMENTS_TOPIC, payment.getId(), PaymentStatus.FAILED.name());
        });
    }

    private PaymentResponse toResponse(Payment payment, Order order) {
        PaymentResponse response = mapper.toResponse(payment);
        response.setOrderStatus(order.getStatus());
        response.setOrderPaymentStatus(order.getPaymentStatus());
        response.setRefunds(mapper.toRefundResponses(refunds.findByPaymentIdOrderByIdAsc(payment.getId())));
        return response;
    }

    private static final class PendingInit {
        private final long paymentId;
        private final long orderId;
        private final String orderCode;
        private final String txnRef;
        private final long amount;
        private final OffsetDateTime createdAt;
        private final OffsetDateTime expiresAt;

        PendingInit(long paymentId, long orderId, String orderCode, String txnRef,
                    long amount, OffsetDateTime createdAt, OffsetDateTime expiresAt) {
            this.paymentId = paymentId;
            this.orderId = orderId;
            this.orderCode = orderCode;
            this.txnRef = txnRef;
            this.amount = amount;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
        }

        long paymentId() {
            return paymentId;
        }

        long orderId() {
            return orderId;
        }

        String orderCode() {
            return orderCode;
        }

        String txnRef() {
            return txnRef;
        }

        long amount() {
            return amount;
        }

        OffsetDateTime createdAt() {
            return createdAt;
        }

        OffsetDateTime expiresAt() {
            return expiresAt;
        }
    }
}

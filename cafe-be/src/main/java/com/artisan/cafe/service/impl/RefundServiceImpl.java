package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.GatewayEventOutcome;
import com.artisan.cafe.common.enums.PaymentMethod;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.RefundRequest;
import com.artisan.cafe.dto.response.PaymentRefundResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.PaymentMapper;
import com.artisan.cafe.model.CashShift;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.model.Payment;
import com.artisan.cafe.model.PaymentGatewayEvent;
import com.artisan.cafe.model.PaymentRefund;
import com.artisan.cafe.repository.CashShiftRepository;
import com.artisan.cafe.repository.EmployeeRepository;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.PaymentGatewayEventRepository;
import com.artisan.cafe.repository.PaymentRefundRepository;
import com.artisan.cafe.repository.PaymentRepository;
import com.artisan.cafe.service.ApprovalService;
import com.artisan.cafe.service.PaymentGateway;
import com.artisan.cafe.service.PaymentGateway.GatewayRefundResult;
import com.artisan.cafe.service.PaymentGateway.RefundCommand;
import com.artisan.cafe.service.RefundService;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class RefundServiceImpl implements RefundService {

    private static final String PAYMENTS_TOPIC = "/topic/staff/payments";
    private static final String ORDERS_TOPIC = "/topic/staff/orders";
    private static final String REFUND_PERMISSION = "ORDER_REFUND";

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final PaymentRepository payments;
    private final PaymentRefundRepository refunds;
    private final PaymentGatewayEventRepository events;
    private final CashShiftRepository shifts;
    private final EmployeeRepository employees;
    private final ApprovalService approvals;
    private final PaymentGateway gateway;
    private final PaymentMapper mapper;
    private final AfterCommitPublisher publisher;
    private final EntityManager em;
    private final TransactionTemplate txNew;

    public RefundServiceImpl(OrderRepository orders, OrderItemRepository items, PaymentRepository payments,
                             PaymentRefundRepository refunds, PaymentGatewayEventRepository events,
                             CashShiftRepository shifts, EmployeeRepository employees, ApprovalService approvals,
                             PaymentGateway gateway, PaymentMapper mapper, AfterCommitPublisher publisher,
                             EntityManager em, PlatformTransactionManager txManager) {
        this.orders = orders;
        this.items = items;
        this.payments = payments;
        this.refunds = refunds;
        this.events = events;
        this.shifts = shifts;
        this.employees = employees;
        this.approvals = approvals;
        this.gateway = gateway;
        this.mapper = mapper;
        this.publisher = publisher;
        this.em = em;
        this.txNew = new TransactionTemplate(txManager);
        this.txNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_PAYMENT')")
    public PaymentRefundResponse refund(long paymentId, RefundRequest request, String clientIp) {
        long employeeId = CurrentUser.employeeId()
                .orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
        PaymentMeta meta = txNew.execute(status -> loadAndCheckMeta(paymentId));
        if (meta.provider() == PaymentProvider.VNPAY && request.getMethod() != PaymentMethod.CASH) {
            return refundViaGateway(paymentId, employeeId, request, clientIp);
        }
        return txNew.execute(status -> executeDirectRefund(paymentId, employeeId, request));
    }

    private PaymentMeta loadAndCheckMeta(long paymentId) {
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        return new PaymentMeta(payment.getOrderId(), payment.getProvider(), payment.getProviderTxnRef(),
                payment.getCreatedAt());
    }

    private PaymentRefundResponse executeDirectRefund(long paymentId, long employeeId, RefundRequest request) {
        long orderId = payments.findOrderIdById(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        Order order = orders.findForUpdate(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
        Payment payment = payments.findForUpdate(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));

        validateRefundable(order, payment, request);
        long approverId = approvals.consume(request.getApprovalToken(), REFUND_PERMISSION, "payment:" + paymentId);

        Long shiftId = null;
        if (request.getMethod() == PaymentMethod.CASH) {
            String reg = CashShiftServiceImpl.normalizeRegister(request.getRegister());
            CashShift shift = shifts.findOpenForUpdate(reg)
                    .orElseThrow(() -> new AppException(ErrorCode.CASH_SHIFT_CLOSED, "Chưa có ca két đang mở"));
            shiftId = shift.getId();
        }

        PaymentRefund refund = buildRefund(paymentId, employeeId, approverId, shiftId, request);
        refunds.saveAndFlush(refund);
        em.refresh(refund);
        em.refresh(payment);
        em.refresh(order);

        publisher.publish(PAYMENTS_TOPIC, payment.getId(), payment.getStatus().name());
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return mapper.toRefundResponse(refund);
    }

    private PaymentRefundResponse refundViaGateway(long paymentId, long employeeId, RefundRequest request, String clientIp) {
        String requestId = UUID.randomUUID().toString().replace("-", "");
        GatewayPrepare prepared = txNew.execute(status -> {
            long orderId = payments.findOrderIdById(paymentId)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
            Order order = orders.findForUpdate(orderId)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
            Payment payment = payments.findForUpdate(paymentId)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));

            if (events.hasUnresolvedRefund(paymentId)) {
                throw new AppException(ErrorCode.REFUND_IN_PROGRESS,
                        "Giao dịch đang có yêu cầu hoàn chưa hoàn tất hoặc cần xử lý");
            }
            long alreadyRefunded = validateRefundable(order, payment, request);
            long approverId = approvals.consume(request.getApprovalToken(), REFUND_PERMISSION, "payment:" + paymentId);
            boolean fullRefund = alreadyRefunded + request.getAmount() == payment.getAmount();
            String staffUser = employees.findById(employeeId).map(e -> e.getUsername() != null ? e.getUsername() : e.getCode())
                    .orElse("staff");

            Map<String, Object> prePayload = new LinkedHashMap<>();
            prePayload.put("requestId", requestId);
            prePayload.put("amount", request.getAmount());
            prePayload.put("reason", request.getReason().trim());
            prePayload.put("approverId", approverId);
            saveEvent(paymentId, payment.getProviderTxnRef(), true, "IN_PROGRESS",
                    GatewayEventOutcome.NEEDS_REVIEW, prePayload);

            return new GatewayPrepare(order.getId(), order.getCode(), payment.getProviderTxnRef(),
                    payment.getCreatedAt(), approverId, fullRefund, staffUser);
        });

        // Gọi HTTP ngoài transaction database (FR-004).
        GatewayRefundResult gatewayResult = gateway.refundTransaction(new RefundCommand(
                requestId,
                prepared.txnRef(),
                request.getAmount(),
                prepared.fullRefund(),
                prepared.txnCreatedAt(),
                prepared.staffUser(),
                clientIp,
                "Hoan tien don " + prepared.orderCode()));

        if (!gatewayResult.isAccepted()) {
            txNew.executeWithoutResult(status -> {
                Map<String, Object> rejectPayload = new LinkedHashMap<>(gatewayResult.getRawPayload());
                rejectPayload.put("requestId", requestId);
                saveEvent(paymentId, prepared.txnRef(), gatewayResult.isSignatureValid(),
                        gatewayResult.getResponseCode(), GatewayEventOutcome.REJECTED, rejectPayload);
            });
            throw new AppException(ErrorCode.PAYMENT_GATEWAY_ERROR, "Cổng thanh toán từ chối hoàn tiền");
        }

        try {
            return txNew.execute(status -> {
                Order order = orders.findForUpdate(prepared.orderId())
                        .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn"));
                Payment payment = payments.findForUpdate(paymentId)
                        .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));

                PaymentRefund refund = buildRefund(paymentId, employeeId, prepared.approverId(), null, request);
                refunds.saveAndFlush(refund);
                em.refresh(refund);
                em.refresh(payment);
                em.refresh(order);

                Map<String, Object> okPayload = new LinkedHashMap<>(gatewayResult.getRawPayload());
                okPayload.put("requestId", requestId);
                okPayload.put("refundId", refund.getId());
                saveEvent(paymentId, prepared.txnRef(), gatewayResult.isSignatureValid(),
                        gatewayResult.getResponseCode(), GatewayEventOutcome.APPLIED, okPayload);

                publisher.publish(PAYMENTS_TOPIC, payment.getId(), payment.getStatus().name());
                publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
                return mapper.toRefundResponse(refund);
            });
        } catch (RuntimeException ex) {
            txNew.executeWithoutResult(status -> {
                Map<String, Object> reviewPayload = new LinkedHashMap<>(gatewayResult.getRawPayload());
                reviewPayload.put("requestId", requestId);
                reviewPayload.put("gatewayAccepted", true);
                reviewPayload.put("error", ex.getMessage());
                saveEvent(paymentId, prepared.txnRef(), gatewayResult.isSignatureValid(),
                        gatewayResult.getResponseCode(), GatewayEventOutcome.NEEDS_REVIEW, reviewPayload);
            });
            throw ex;
        }
    }

    private long validateRefundable(Order order, Payment payment, RefundRequest request) {
        if (payment.getStatus() != PaymentStatus.PAID) {
            throw new AppException(ErrorCode.REFUND_INVALID, "Giao dịch chưa thu hoặc đã hoàn hết");
        }
        long done = refunds.sumAmountByPaymentId(payment.getId());
        if (done + request.getAmount() > payment.getAmount()) {
            throw new AppException(ErrorCode.REFUND_EXCEEDS, "Số tiền hoàn vượt quá số đã thu");
        }
        if (request.getOrderItemId() != null) {
            OrderItem item = items.findById(request.getOrderItemId())
                    .filter(i -> i.getOrder().getId().equals(order.getId()))
                    .orElseThrow(() -> new AppException(ErrorCode.REFUND_INVALID, "Món không thuộc đơn"));
            if (item.getLineTotal() <= 0) {
                throw new AppException(ErrorCode.REFUND_INVALID, "Món không hợp lệ để hoàn");
            }
        }
        return done;
    }

    private static PaymentRefund buildRefund(long paymentId, long employeeId, long approverId,
                                             Long shiftId, RefundRequest request) {
        PaymentRefund refund = new PaymentRefund();
        refund.setPaymentId(paymentId);
        refund.setOrderItemId(request.getOrderItemId());
        refund.setMethod(request.getMethod());
        refund.setAmount(request.getAmount());
        refund.setReason(request.getReason().trim());
        refund.setCashShiftId(shiftId);
        refund.setApprovedBy(approverId);
        refund.setCreatedBy(employeeId);
        return refund;
    }

    private void saveEvent(long paymentId, String txnRef, boolean signatureValid, String responseCode,
                           GatewayEventOutcome outcome, Map<String, Object> payload) {
        PaymentGatewayEvent event = new PaymentGatewayEvent();
        event.setProvider(PaymentProvider.VNPAY);
        event.setKind(GatewayEventKind.REFUND);
        event.setTxnRef(txnRef);
        event.setPaymentId(paymentId);
        event.setSignatureValid(signatureValid);
        event.setResponseCode(responseCode);
        event.setOutcome(outcome);
        event.setPayload(payload);
        events.saveAndFlush(event);
    }

    private static final class PaymentMeta {
        private final long orderId;
        private final PaymentProvider provider;
        private final String txnRef;
        private final OffsetDateTime createdAt;

        PaymentMeta(long orderId, PaymentProvider provider, String txnRef, OffsetDateTime createdAt) {
            this.orderId = orderId;
            this.provider = provider;
            this.txnRef = txnRef;
            this.createdAt = createdAt;
        }

        PaymentProvider provider() {
            return provider;
        }
    }

    private static final class GatewayPrepare {
        private final long orderId;
        private final String orderCode;
        private final String txnRef;
        private final OffsetDateTime txnCreatedAt;
        private final long approverId;
        private final boolean fullRefund;
        private final String staffUser;

        GatewayPrepare(long orderId, String orderCode, String txnRef, OffsetDateTime txnCreatedAt,
                       long approverId, boolean fullRefund, String staffUser) {
            this.orderId = orderId;
            this.orderCode = orderCode;
            this.txnRef = txnRef;
            this.txnCreatedAt = txnCreatedAt;
            this.approverId = approverId;
            this.fullRefund = fullRefund;
            this.staffUser = staffUser;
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

        OffsetDateTime txnCreatedAt() {
            return txnCreatedAt;
        }

        long approverId() {
            return approverId;
        }

        boolean fullRefund() {
            return fullRefund;
        }

        String staffUser() {
            return staffUser;
        }
    }
}

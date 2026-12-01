package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.GatewayEventOutcome;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.PaymentReviewEventResponse;
import com.artisan.cafe.dto.response.VnpayIpnResponse;
import com.artisan.cafe.mapper.PaymentMapper;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.Payment;
import com.artisan.cafe.model.PaymentGatewayEvent;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.PaymentGatewayEventRepository;
import com.artisan.cafe.repository.PaymentRepository;
import com.artisan.cafe.service.GatewayResultService;
import com.artisan.cafe.service.PaymentGateway;
import com.artisan.cafe.service.PaymentGateway.GatewayNotification;
import com.artisan.cafe.service.PaymentGateway.GatewayQueryResult;
import jakarta.persistence.EntityManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GatewayResultServiceImpl implements GatewayResultService {

    private static final String PAYMENTS_TOPIC = "/topic/staff/payments";
    private static final String ORDERS_TOPIC = "/topic/staff/orders";

    private final PaymentGateway gateway;
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final PaymentGatewayEventRepository events;
    private final PaymentMapper mapper;
    private final AfterCommitPublisher publisher;
    private final NotificationWriter notifications;
    private final EntityManager em;

    @Override
    @Transactional
    public VnpayIpnResponse handleIpn(Map<String, String> params) {
        GatewayNotification note = gateway.parseCallback(params);
        if (!note.isSignatureValid()) {
            saveEvent(GatewayEventKind.IPN, note.getTxnRef(), null, false,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return new VnpayIpnResponse("97", "Invalid signature");
        }
        Optional<Long> orderIdOpt = note.getTxnRef() == null ? Optional.empty()
                : payments.findOrderIdByProviderTxnRef(note.getTxnRef());
        if (orderIdOpt.isEmpty()) {
            saveEvent(GatewayEventKind.IPN, note.getTxnRef(), null, true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return new VnpayIpnResponse("01", "Order not found");
        }

        // Luôn khóa đơn trước, giao dịch sau để khớp thứ tự khóa với trigger.
        Order order = orders.findForUpdate(orderIdOpt.get()).orElseThrow();
        Payment payment = payments.findForUpdateByProviderTxnRef(note.getTxnRef()).orElseThrow();

        if (note.getAmountVnd() != payment.getAmount()) {
            saveEvent(GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return new VnpayIpnResponse("04", "Invalid amount");
        }
        if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED) {
            saveEvent(GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.DUPLICATE, note.getRawPayload());
            return new VnpayIpnResponse("02", "Order already confirmed");
        }

        if (note.isSuccess()) {
            applySuccess(GatewayEventKind.IPN, order, payment, note.getExternalRef(),
                    note.getResponseCode(), note.getRawPayload());
        } else {
            applyFailure(GatewayEventKind.IPN, order, payment, note.getResponseCode(), note.getRawPayload());
        }
        return new VnpayIpnResponse("00", "Confirm Success");
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TxnMetadata> findTxnMetadata(String txnRef) {
        if (txnRef == null || txnRef.isBlank()) {
            return Optional.empty();
        }
        return payments.findByProviderTxnRef(txnRef).flatMap(p -> orders.findById(p.getOrderId())
                .map(o -> new TxnMetadata(p.getId(), o.getId(), o.getCode(), p.getProviderTxnRef(), p.getCreatedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TxnMetadata> findPaymentMetadata(long paymentId) {
        return payments.findById(paymentId).filter(p -> p.getProviderTxnRef() != null)
                .flatMap(p -> orders.findById(p.getOrderId())
                        .map(o -> new TxnMetadata(p.getId(), o.getId(), o.getCode(), p.getProviderTxnRef(), p.getCreatedAt())));
    }

    @Override
    @Transactional
    public void recordRejectedEvent(GatewayEventKind kind, String txnRef, Long paymentId,
                                    boolean signatureValid, String responseCode, Map<String, Object> payload) {
        saveEvent(kind, txnRef, paymentId, signatureValid, responseCode, GatewayEventOutcome.REJECTED, payload);
    }

    @Override
    @Transactional
    public String applyQueryResult(GatewayEventKind kind, String txnRef, GatewayQueryResult queryResult,
                                   Map<String, String> rawParams) {
        if (!queryResult.isSignatureValid()) {
            saveEvent(kind, txnRef, null, false, queryResult.getResponseCode(),
                    GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return "INVALID_SIGNATURE";
        }
        Optional<Long> orderIdOpt = payments.findOrderIdByProviderTxnRef(txnRef);
        if (orderIdOpt.isEmpty()) {
            saveEvent(kind, txnRef, null, true, queryResult.getResponseCode(),
                    GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return "NOT_FOUND";
        }

        Order order = orders.findForUpdate(orderIdOpt.get()).orElseThrow();
        Payment payment = payments.findForUpdateByProviderTxnRef(txnRef).orElseThrow();

        if (queryResult.getAmountVnd() > 0 && queryResult.getAmountVnd() != payment.getAmount()) {
            saveEvent(kind, txnRef, payment.getId(), true, queryResult.getResponseCode(),
                    GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return "REJECTED";
        }
        if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED) {
            saveEvent(kind, txnRef, payment.getId(), true, queryResult.getResponseCode(),
                    GatewayEventOutcome.DUPLICATE, queryResult.getRawPayload());
            return payment.getStatus().name();
        }
        if (queryResult.isPaid()) {
            GatewayEventOutcome outcome = applySuccess(kind, order, payment, queryResult.getExternalRef(),
                    queryResult.getResponseCode(), queryResult.getRawPayload());
            return outcome == GatewayEventOutcome.NEEDS_REVIEW ? "NEEDS_REVIEW" : "PAID";
        }
        if (queryResult.isNotPaidYet()) {
            applyFailure(kind, order, payment, queryResult.getResponseCode(), queryResult.getRawPayload());
            return "FAILED";
        }
        saveEvent(kind, txnRef, payment.getId(), true, queryResult.getResponseCode(),
                GatewayEventOutcome.NEEDS_REVIEW, queryResult.getRawPayload());
        return "NEEDS_REVIEW";
    }

    @Override
    @Transactional
    public boolean applyExpiryQuery(long paymentId, GatewayQueryResult queryResult) {
        Optional<Long> orderIdOpt = payments.findOrderIdById(paymentId);
        if (orderIdOpt.isEmpty()) {
            return false;
        }
        Order order = orders.findForUpdate(orderIdOpt.get()).orElse(null);
        if (order == null) {
            return false;
        }
        Payment payment = payments.lockPendingSkipLocked(paymentId).orElse(null);
        if (payment == null) {
            return false;
        }
        String txnRef = payment.getProviderTxnRef();
        if (!queryResult.isSignatureValid()) {
            saveEvent(GatewayEventKind.QUERY, txnRef, payment.getId(), false, queryResult.getResponseCode(),
                    GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return false;
        }
        if (queryResult.isPaid()) {
            if (queryResult.getAmountVnd() > 0 && queryResult.getAmountVnd() != payment.getAmount()) {
                saveEvent(GatewayEventKind.QUERY, txnRef, payment.getId(), true, queryResult.getResponseCode(),
                        GatewayEventOutcome.NEEDS_REVIEW, queryResult.getRawPayload());
                return false;
            }
            applySuccess(GatewayEventKind.QUERY, order, payment, queryResult.getExternalRef(),
                    queryResult.getResponseCode(), queryResult.getRawPayload());
            return true;
        }
        if (queryResult.isNotPaidYet()) {
            applyFailure(GatewayEventKind.QUERY, order, payment, queryResult.getResponseCode(),
                    queryResult.getRawPayload());
            return true;
        }
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    public PageResponse<PaymentReviewEventResponse> needsReview(int page, int size) {
        Page<PaymentGatewayEvent> found = events.findUnresolvedNeedsReview(
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)));
        return new PageResponse<>(found, mapper.toReviewResponses(found.getContent()));
    }

    private GatewayEventOutcome applySuccess(GatewayEventKind kind, Order order, Payment payment,
                                             String externalRef, String responseCode, Map<String, Object> payload) {
        em.flush();
        String ruleError = markPaidWithSavepoint(payment.getId(), externalRef);
        if (ruleError != null) {
            Map<String, Object> reviewPayload = new LinkedHashMap<>(payload);
            reviewPayload.put("ruleError", ruleError);
            saveEvent(kind, payment.getProviderTxnRef(), payment.getId(), true,
                    responseCode, GatewayEventOutcome.NEEDS_REVIEW, reviewPayload);
            return GatewayEventOutcome.NEEDS_REVIEW;
        }
        em.refresh(payment);
        em.refresh(order);
        notifications.onPaymentPaid(order, payment.getAmount());
        saveEvent(kind, payment.getProviderTxnRef(), payment.getId(), true,
                responseCode, GatewayEventOutcome.APPLIED, payload);
        publisher.publish(PAYMENTS_TOPIC, payment.getId(), PaymentStatus.PAID.name());
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return GatewayEventOutcome.APPLIED;
    }

    private void applyFailure(GatewayEventKind kind, Order order, Payment payment,
                              String responseCode, Map<String, Object> payload) {
        if (payment.getStatus() == PaymentStatus.PENDING) {
            payment.setStatus(PaymentStatus.FAILED);
            em.flush();
            em.refresh(order);
            publisher.publish(PAYMENTS_TOPIC, payment.getId(), PaymentStatus.FAILED.name());
            publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        }
        saveEvent(kind, payment.getProviderTxnRef(), payment.getId(), true,
                responseCode, GatewayEventOutcome.APPLIED, payload);
    }

    private String markPaidWithSavepoint(long paymentId, String externalRef) {
        return em.unwrap(Session.class).doReturningWork(conn -> {
            Savepoint sp = conn.setSavepoint("vnpay_paid");
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE payments SET status = 'PAID', external_ref = ?, paid_at = COALESCE(paid_at, now()) WHERE id = ?")) {
                ps.setString(1, externalRef);
                ps.setLong(2, paymentId);
                ps.executeUpdate();
                conn.releaseSavepoint(sp);
                return null;
            } catch (SQLException e) {
                conn.rollback(sp);
                conn.releaseSavepoint(sp);
                if ("P0001".equals(e.getSQLState())) {
                    return e.getMessage();
                }
                throw e;
            }
        });
    }

    private void saveEvent(GatewayEventKind kind, String txnRef, Long paymentId, boolean signatureValid,
                           String responseCode, GatewayEventOutcome outcome, Map<String, Object> payload) {
        PaymentGatewayEvent event = new PaymentGatewayEvent();
        event.setProvider(PaymentProvider.VNPAY);
        event.setKind(kind);
        event.setTxnRef(txnRef);
        event.setPaymentId(paymentId);
        event.setSignatureValid(signatureValid);
        event.setResponseCode(responseCode);
        event.setOutcome(outcome);
        event.setPayload(payload == null ? Map.of() : payload);
        events.saveAndFlush(event);
    }
}

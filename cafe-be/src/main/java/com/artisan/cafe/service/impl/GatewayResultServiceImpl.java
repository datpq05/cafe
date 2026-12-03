package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.GatewayEventOutcome;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.common.enums.OrderStatus;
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
import com.artisan.cafe.service.PaymentGateway.GatewayNotification;
import com.artisan.cafe.service.PaymentGateway.GatewayQueryResult;
import jakarta.persistence.EntityManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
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

    private final PaymentGatewayRegistry registry;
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
        GatewayNotification note = registry.get(PaymentProvider.VNPAY).parseCallback(params);
        if (!note.isSignatureValid()) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.IPN, note.getTxnRef(), null, false,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return new VnpayIpnResponse("97", "Invalid signature");
        }
        Optional<Long> orderIdOpt = note.getTxnRef() == null ? Optional.empty()
                : payments.findOrderIdByProviderTxnRef(note.getTxnRef());
        if (orderIdOpt.isEmpty()) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.IPN, note.getTxnRef(), null, true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return new VnpayIpnResponse("01", "Order not found");
        }

        // Luôn khóa đơn trước, giao dịch sau để khớp thứ tự khóa với trigger.
        Order order = orders.findForUpdate(orderIdOpt.get()).orElseThrow();
        Payment payment = payments.findForUpdateByProviderTxnRef(note.getTxnRef()).orElseThrow();

        if (payment.getProvider() != PaymentProvider.VNPAY) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return new VnpayIpnResponse("01", "Order not found");
        }
        if (note.getAmountVnd() != payment.getAmount()) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return new VnpayIpnResponse("04", "Invalid amount");
        }
        if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.DUPLICATE, note.getRawPayload());
            return new VnpayIpnResponse("02", "Order already confirmed");
        }

        if (note.isSuccess()) {
            applySuccess(PaymentProvider.VNPAY, GatewayEventKind.IPN, order, payment, note.getExternalRef(),
                    note.getResponseCode(), note.getRawPayload());
        } else if (note.isDefinitiveFailure()) {
            if (payment.getStatus() == PaymentStatus.FAILED) {
                saveEvent(PaymentProvider.VNPAY, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                        note.getResponseCode(), GatewayEventOutcome.DUPLICATE, note.getRawPayload());
            } else {
                applyFailure(PaymentProvider.VNPAY, GatewayEventKind.IPN, order, payment,
                        note.getResponseCode(), note.getRawPayload());
            }
        } else {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.NEEDS_REVIEW, note.getRawPayload());
        }
        return new VnpayIpnResponse("00", "Confirm Success");
    }

    @Override
    @Transactional
    public MomoIpnStatus handleMomoIpn(Map<String, Object> body) {
        Map<String, String> params = toStringMap(body);
        GatewayNotification note = registry.get(PaymentProvider.MOMO).parseCallback(params);
        if (!note.isSignatureValid()) {
            saveEvent(PaymentProvider.MOMO, GatewayEventKind.IPN, note.getTxnRef(), null, false,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return MomoIpnStatus.INVALID_SIGNATURE;
        }
        Optional<Long> orderIdOpt = note.getTxnRef() == null ? Optional.empty()
                : payments.findOrderIdByProviderTxnRef(note.getTxnRef());
        if (orderIdOpt.isEmpty()) {
            saveEvent(PaymentProvider.MOMO, GatewayEventKind.IPN, note.getTxnRef(), null, true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return MomoIpnStatus.NOT_FOUND;
        }

        // Luôn khóa đơn trước, giao dịch sau để khớp thứ tự khóa với trigger.
        Order order = orders.findForUpdate(orderIdOpt.get()).orElseThrow();
        Payment payment = payments.findForUpdateByProviderTxnRef(note.getTxnRef()).orElseThrow();

        if (payment.getProvider() != PaymentProvider.MOMO) {
            saveEvent(PaymentProvider.MOMO, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return MomoIpnStatus.PROVIDER_MISMATCH;
        }
        if (note.getAmountVnd() != payment.getAmount()) {
            saveEvent(PaymentProvider.MOMO, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return MomoIpnStatus.INVALID_AMOUNT;
        }
        if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED) {
            saveEvent(PaymentProvider.MOMO, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.DUPLICATE, note.getRawPayload());
            return MomoIpnStatus.DUPLICATE;
        }

        if (note.isSuccess()) {
            applySuccess(PaymentProvider.MOMO, GatewayEventKind.IPN, order, payment, note.getExternalRef(),
                    note.getResponseCode(), note.getRawPayload());
        } else if (note.isDefinitiveFailure()) {
            if (payment.getStatus() == PaymentStatus.FAILED) {
                saveEvent(PaymentProvider.MOMO, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                        note.getResponseCode(), GatewayEventOutcome.DUPLICATE, note.getRawPayload());
            } else {
                applyFailure(PaymentProvider.MOMO, GatewayEventKind.IPN, order, payment,
                        note.getResponseCode(), note.getRawPayload());
            }
        } else {
            saveEvent(PaymentProvider.MOMO, GatewayEventKind.IPN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.NEEDS_REVIEW, note.getRawPayload());
        }
        return MomoIpnStatus.APPLIED;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TxnMetadata> findTxnMetadata(String txnRef) {
        if (txnRef == null || txnRef.isBlank()) {
            return Optional.empty();
        }
        return payments.findByProviderTxnRef(txnRef)
                .filter(p -> p.getProvider() != null)
                .flatMap(p -> orders.findById(p.getOrderId())
                        .map(o -> new TxnMetadata(p.getId(), o.getId(), o.getCode(),
                                p.getProviderTxnRef(), p.getCreatedAt(), p.getProvider())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TxnMetadata> findPaymentMetadata(long paymentId) {
        return payments.findById(paymentId)
                .filter(p -> p.getProvider() != null && p.getProviderTxnRef() != null)
                .flatMap(p -> orders.findById(p.getOrderId())
                        .map(o -> new TxnMetadata(p.getId(), o.getId(), o.getCode(),
                                p.getProviderTxnRef(), p.getCreatedAt(), p.getProvider())));
    }

    @Override
    @Transactional
    public void recordRejectedEvent(PaymentProvider provider, GatewayEventKind kind, String txnRef, Long paymentId,
                                    boolean signatureValid, String responseCode, Map<String, Object> payload) {
        saveEvent(provider, kind, txnRef, paymentId, signatureValid, responseCode, GatewayEventOutcome.REJECTED, payload);
    }

    @Override
    @Transactional
    public void recordQueryUncertain(PaymentProvider provider, GatewayEventKind kind, String txnRef, long paymentId) {
        saveEvent(provider, kind, txnRef, paymentId, false, "QUERY_ERROR",
                GatewayEventOutcome.NEEDS_REVIEW, Map.of("reason", "QUERY_ERROR"));
    }

    @Override
    @Transactional
    public String applySignedFailure(PaymentProvider provider, GatewayEventKind kind, GatewayNotification note) {
        if (!note.isSignatureValid() || !note.isDefinitiveFailure()) {
            saveEvent(provider, kind, note.getTxnRef(), null, note.isSignatureValid(),
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return "REJECTED";
        }
        Optional<Long> orderId = note.getTxnRef() == null ? Optional.empty()
                : payments.findOrderIdByProviderTxnRef(note.getTxnRef());
        if (orderId.isEmpty()) {
            saveEvent(provider, kind, note.getTxnRef(), null, true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return "NOT_FOUND";
        }
        Order order = orders.findForUpdate(orderId.get()).orElseThrow();
        Payment payment = payments.findForUpdateByProviderTxnRef(note.getTxnRef()).orElseThrow();
        if (payment.getProvider() != provider || payment.getAmount() != note.getAmountVnd()) {
            saveEvent(provider, kind, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, note.getRawPayload());
            return "REJECTED";
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            saveEvent(provider, kind, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.DUPLICATE, note.getRawPayload());
            return payment.getStatus() == PaymentStatus.PAID ? "PAID" : "DUPLICATE";
        }
        applyFailure(provider, kind, order, payment, note.getResponseCode(), note.getRawPayload());
        return "FAILED";
    }

    @Override
    @Transactional
    public String applyTrustedSignedVnpayReturn(GatewayNotification note) {
        Map<String, Object> payload = new LinkedHashMap<>(note.getRawPayload());
        payload.put("trustedSignedReturn", true);
        if (!note.isSignatureValid() || !note.isSuccess()) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.RETURN, note.getTxnRef(), null,
                    note.isSignatureValid(), note.getResponseCode(), GatewayEventOutcome.REJECTED, payload);
            return "REJECTED";
        }
        Optional<Long> orderId = note.getTxnRef() == null ? Optional.empty()
                : payments.findOrderIdByProviderTxnRef(note.getTxnRef());
        if (orderId.isEmpty()) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.RETURN, note.getTxnRef(), null, true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, payload);
            return "NOT_FOUND";
        }
        Order order = orders.findForUpdate(orderId.get()).orElseThrow();
        Payment payment = payments.findForUpdateByProviderTxnRef(note.getTxnRef()).orElseThrow();
        if (payment.getProvider() != PaymentProvider.VNPAY || note.getAmountVnd() != payment.getAmount()) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.RETURN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.REJECTED, payload);
            return "REJECTED";
        }
        if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED) {
            saveEvent(PaymentProvider.VNPAY, GatewayEventKind.RETURN, note.getTxnRef(), payment.getId(), true,
                    note.getResponseCode(), GatewayEventOutcome.DUPLICATE, payload);
            return payment.getStatus().name();
        }
        GatewayEventOutcome outcome = applySuccess(PaymentProvider.VNPAY, GatewayEventKind.RETURN, order, payment,
                note.getExternalRef(), note.getResponseCode(), payload);
        return outcome == GatewayEventOutcome.NEEDS_REVIEW ? "NEEDS_REVIEW" : "PAID";
    }

    @Override
    @Transactional
    public String applyQueryResult(PaymentProvider provider, GatewayEventKind kind, String txnRef,
                                   GatewayQueryResult queryResult, Map<String, String> rawParams) {
        if (!queryResult.isSignatureValid()) {
            saveEvent(provider, kind, txnRef, null, false, queryResult.getResponseCode(),
                    GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return "INVALID_SIGNATURE";
        }
        Optional<Long> orderIdOpt = payments.findOrderIdByProviderTxnRef(txnRef);
        if (orderIdOpt.isEmpty()) {
            saveEvent(provider, kind, txnRef, null, true, queryResult.getResponseCode(),
                    GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return "NOT_FOUND";
        }

        Order order = orders.findForUpdate(orderIdOpt.get()).orElseThrow();
        Payment payment = payments.findForUpdateByProviderTxnRef(txnRef).orElseThrow();
        PaymentProvider actualProvider = payment.getProvider() != null ? payment.getProvider() : provider;

        if (actualProvider != provider) {
            saveEvent(provider, kind, txnRef, payment.getId(), true, queryResult.getResponseCode(),
                    GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return "REJECTED";
        }
        if (queryResult.getAmountVnd() > 0 && queryResult.getAmountVnd() != payment.getAmount()) {
            saveEvent(actualProvider, kind, txnRef, payment.getId(), true, queryResult.getResponseCode(),
                    GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return "REJECTED";
        }
        if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED) {
            saveEvent(actualProvider, kind, txnRef, payment.getId(), true, queryResult.getResponseCode(),
                    GatewayEventOutcome.DUPLICATE, queryResult.getRawPayload());
            return payment.getStatus().name();
        }
        if (queryResult.isPaid()) {
            GatewayEventOutcome outcome = applySuccess(actualProvider, kind, order, payment,
                    queryResult.getExternalRef(), queryResult.getResponseCode(), queryResult.getRawPayload());
            return outcome == GatewayEventOutcome.NEEDS_REVIEW ? "NEEDS_REVIEW" : "PAID";
        }
        if (queryResult.isNotPaidYet()) {
            applyFailure(actualProvider, kind, order, payment, queryResult.getResponseCode(),
                    queryResult.getRawPayload());
            return "FAILED";
        }
        saveEvent(actualProvider, kind, txnRef, payment.getId(), true, queryResult.getResponseCode(),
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
        if (payment == null || payment.getProvider() == null) {
            return false;
        }
        PaymentProvider provider = payment.getProvider();
        String txnRef = payment.getProviderTxnRef();
        if (!queryResult.isSignatureValid()) {
            saveEvent(provider, GatewayEventKind.QUERY, txnRef, payment.getId(), false,
                    queryResult.getResponseCode(), GatewayEventOutcome.REJECTED, queryResult.getRawPayload());
            return false;
        }
        if (queryResult.isPaid()) {
            if (queryResult.getAmountVnd() > 0 && queryResult.getAmountVnd() != payment.getAmount()) {
                saveEvent(provider, GatewayEventKind.QUERY, txnRef, payment.getId(), true,
                        queryResult.getResponseCode(), GatewayEventOutcome.NEEDS_REVIEW, queryResult.getRawPayload());
                return false;
            }
            applySuccess(provider, GatewayEventKind.QUERY, order, payment, queryResult.getExternalRef(),
                    queryResult.getResponseCode(), queryResult.getRawPayload());
            return true;
        }
        if (queryResult.isNotPaidYet()) {
            applyFailure(provider, GatewayEventKind.QUERY, order, payment, queryResult.getResponseCode(),
                    queryResult.getRawPayload());
            return true;
        }
        // Khóa payment đã giữ: chỉ lưu một lần cho mỗi cặp mã phản hồi/trạng thái, kể cả khi job chạy mỗi phút.
        String code = Objects.toString(queryResult.getResponseCode(), "");
        String status = Objects.toString(queryResult.getTransactionStatus(), "");
        Number duplicates = (Number) em.createNativeQuery("""
                SELECT count(*) FROM payment_gateway_events
                WHERE payment_id = ?1 AND kind = 'QUERY' AND outcome = 'NEEDS_REVIEW'
                  AND coalesce(response_code, '') = ?2
                  AND coalesce(payload ->> '_queryTransactionStatus', '') = ?3
                """).setParameter(1, paymentId).setParameter(2, code)
                .setParameter(3, status).getSingleResult();
        if (duplicates.longValue() == 0) {
            Map<String, Object> payload = new LinkedHashMap<>(queryResult.getRawPayload());
            payload.put("_queryTransactionStatus", status);
            saveEvent(provider, GatewayEventKind.QUERY, txnRef, payment.getId(), true,
                    queryResult.getResponseCode(), GatewayEventOutcome.NEEDS_REVIEW, payload);
        }
        return false;
    }

    @Override
    @Transactional
    public void recordUnconfiguredReview(long paymentId) {
        Payment payment = payments.findById(paymentId).orElse(null);
        if (payment == null || payment.getProvider() == null || payment.getStatus() != PaymentStatus.PENDING) {
            return;
        }
        if (events.existsByPaymentIdAndOutcome(paymentId, GatewayEventOutcome.NEEDS_REVIEW)) {
            return;
        }
        Map<String, Object> payload = Map.of(
                "reason", "GATEWAY_UNCONFIGURED",
                "provider", payment.getProvider().name());
        saveEvent(payment.getProvider(), GatewayEventKind.QUERY, payment.getProviderTxnRef(), payment.getId(),
                false, "UNCONFIGURED", GatewayEventOutcome.NEEDS_REVIEW, payload);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('REPORT_VIEW')")
    public PageResponse<PaymentReviewEventResponse> needsReview(int page, int size) {
        Page<PaymentGatewayEvent> found = events.findUnresolvedNeedsReview(
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100)));
        return new PageResponse<>(found, mapper.toReviewResponses(found.getContent()));
    }

    private GatewayEventOutcome applySuccess(PaymentProvider provider, GatewayEventKind kind, Order order,
                                             Payment payment, String externalRef, String responseCode,
                                             Map<String, Object> payload) {
        boolean wasPending = order.getStatus() == OrderStatus.PENDING;
        em.flush();
        String ruleError = markPaidWithSavepoint(payment.getId(), externalRef);
        if (ruleError != null) {
            Map<String, Object> reviewPayload = new LinkedHashMap<>(payload);
            reviewPayload.put("ruleError", ruleError);
            saveEvent(provider, kind, payment.getProviderTxnRef(), payment.getId(), true,
                    responseCode, GatewayEventOutcome.NEEDS_REVIEW, reviewPayload);
            return GatewayEventOutcome.NEEDS_REVIEW;
        }
        em.refresh(payment);
        em.refresh(order);
        if (wasPending && order.getStatus() == OrderStatus.CONFIRMED) {
            notifications.onOrderStatus(order);
            publisher.publishQueue(order);
        }
        notifications.onPaymentPaid(order, payment.getAmount());
        saveEvent(provider, kind, payment.getProviderTxnRef(), payment.getId(), true,
                responseCode, GatewayEventOutcome.APPLIED, payload);
        publisher.publish(PAYMENTS_TOPIC, payment.getId(), PaymentStatus.PAID.name());
        publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        return GatewayEventOutcome.APPLIED;
    }

    private void applyFailure(PaymentProvider provider, GatewayEventKind kind, Order order, Payment payment,
                              String responseCode, Map<String, Object> payload) {
        if (payment.getStatus() == PaymentStatus.PENDING) {
            payment.setStatus(PaymentStatus.FAILED);
            em.flush();
            em.refresh(order);
            publisher.publish(PAYMENTS_TOPIC, payment.getId(), PaymentStatus.FAILED.name());
            publisher.publish(ORDERS_TOPIC, order.getId(), order.getStatus().name());
        }
        saveEvent(provider, kind, payment.getProviderTxnRef(), payment.getId(), true,
                responseCode, GatewayEventOutcome.APPLIED, payload);
    }

    private String markPaidWithSavepoint(long paymentId, String externalRef) {
        return em.unwrap(Session.class).doReturningWork(conn -> {
            Savepoint sp = conn.setSavepoint("gateway_paid");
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

    private void saveEvent(PaymentProvider provider, GatewayEventKind kind, String txnRef, Long paymentId,
                           boolean signatureValid, String responseCode, GatewayEventOutcome outcome,
                           Map<String, Object> payload) {
        PaymentGatewayEvent event = new PaymentGatewayEvent();
        event.setProvider(provider);
        event.setKind(kind);
        event.setTxnRef(txnRef);
        event.setPaymentId(paymentId);
        event.setSignatureValid(signatureValid);
        event.setResponseCode(responseCode);
        event.setOutcome(outcome);
        event.setPayload(payload == null ? Map.of() : payload);
        events.saveAndFlush(event);
    }

    private static Map<String, String> toStringMap(Map<String, Object> body) {
        Map<String, String> params = new LinkedHashMap<>();
        if (body != null) {
            body.forEach((k, v) -> {
                if (k != null) {
                    params.put(k, v == null ? "" : Objects.toString(v));
                }
            });
        }
        return params;
    }
}

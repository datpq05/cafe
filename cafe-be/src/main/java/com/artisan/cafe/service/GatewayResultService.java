package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.PaymentReviewEventResponse;
import com.artisan.cafe.dto.response.VnpayIpnResponse;
import com.artisan.cafe.service.PaymentGateway.GatewayQueryResult;
import com.artisan.cafe.service.PaymentGateway.GatewayNotification;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.Getter;

public interface GatewayResultService {

    enum MomoIpnStatus {
        APPLIED,
        DUPLICATE,
        INVALID_SIGNATURE,
        NOT_FOUND,
        INVALID_AMOUNT,
        PROVIDER_MISMATCH
    }

    VnpayIpnResponse handleIpn(Map<String, String> params);

    MomoIpnStatus handleMomoIpn(Map<String, Object> body);

    Optional<TxnMetadata> findTxnMetadata(String txnRef);

    Optional<TxnMetadata> findPaymentMetadata(long paymentId);

    void recordRejectedEvent(PaymentProvider provider, GatewayEventKind kind, String txnRef, Long paymentId,
                             boolean signatureValid, String responseCode, Map<String, Object> payload);

    String applyQueryResult(PaymentProvider provider, GatewayEventKind kind, String txnRef,
                             GatewayQueryResult queryResult, Map<String, String> rawParams);

    String applySignedFailure(PaymentProvider provider, GatewayEventKind kind, GatewayNotification notification);

    String applyTrustedSignedVnpayReturn(GatewayNotification notification);

    void recordQueryUncertain(PaymentProvider provider, GatewayEventKind kind, String txnRef, long paymentId);

    boolean applyExpiryQuery(long paymentId, GatewayQueryResult queryResult);

    void recordUnconfiguredReview(long paymentId);

    PageResponse<PaymentReviewEventResponse> needsReview(int page, int size);

    @Getter
    @AllArgsConstructor
    final class TxnMetadata {
        private final long paymentId;
        private final long orderId;
        private final String orderCode;
        private final String txnRef;
        private final OffsetDateTime createdAt;
        private final PaymentProvider provider;
    }
}

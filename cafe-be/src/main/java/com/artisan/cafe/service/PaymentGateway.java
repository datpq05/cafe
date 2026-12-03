package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.PaymentProvider;
import java.time.OffsetDateTime;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Giao diện cổng thanh toán tách khỏi chi tiết từng cổng (VNPAY, MoMo). */
public interface PaymentGateway {

    PaymentProvider provider();

    default String displayName() {
        return provider().displayName();
    }

    boolean isConfigured();

    default long minAmountVnd() {
        return 1_000L;
    }

    default long maxAmountVnd() {
        return 1_000_000_000L;
    }

    String createPaymentUrl(CreateUrlCommand command);

    default CreateGatewayResult createPayment(CreateUrlCommand command) {
        return new CreateGatewayResult(createPaymentUrl(command), null, null);
    }

    GatewayNotification parseCallback(Map<String, String> params);

    GatewayQueryResult queryTransaction(QueryCommand command);

    GatewayRefundResult refundTransaction(RefundCommand command);

    @Getter
    @AllArgsConstructor
    final class CreateUrlCommand {
        private final String txnRef;
        private final long amountVnd;
        private final String orderInfo;
        private final String clientIp;
        private final OffsetDateTime createdAt;
        private final OffsetDateTime expiresAt;
    }

    @Getter
    @AllArgsConstructor
    final class GatewayNotification {
        private final boolean signatureValid;
        private final String txnRef;
        private final long amountVnd;
        private final String responseCode;
        private final String transactionStatus;
        private final String externalRef;
        private final boolean success;
        private final boolean definitiveFailure;
        private final Map<String, Object> rawPayload;
    }

    @Getter
    @AllArgsConstructor
    final class QueryCommand {
        private final String requestId;
        private final String txnRef;
        private final OffsetDateTime transactionDate;
        private final String clientIp;
        private final String orderInfo;
    }

    @Getter
    @AllArgsConstructor
    final class GatewayQueryResult {
        private final boolean signatureValid;
        private final String txnRef;
        private final long amountVnd;
        private final String responseCode;
        private final String transactionStatus;
        private final String externalRef;
        private final boolean paid;
        private final boolean notPaidYet;
        private final Map<String, Object> rawPayload;
    }

    @Getter
    @AllArgsConstructor
    final class CreateGatewayResult {
        private final String payUrl;
        private final String qrCodeUrl;
        private final String deeplink;
    }

    @Getter
    @AllArgsConstructor
    final class RefundCommand {
        private final String requestId;
        private final String txnRef;
        private final long amountVnd;
        private final boolean fullRefund;
        private final OffsetDateTime transactionDate;
        private final String createdBy;
        private final String clientIp;
        private final String orderInfo;
        private final String externalRef;

        public RefundCommand(String requestId, String txnRef, long amountVnd, boolean fullRefund,
                             OffsetDateTime transactionDate, String createdBy, String clientIp,
                             String orderInfo) {
            this(requestId, txnRef, amountVnd, fullRefund, transactionDate, createdBy, clientIp, orderInfo, null);
        }
    }

    @Getter
    @AllArgsConstructor
    final class GatewayRefundResult {
        private final boolean accepted;
        private final boolean signatureValid;
        private final String responseCode;
        private final String message;
        private final Map<String, Object> rawPayload;
    }
}

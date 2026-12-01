package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.PaymentProvider;
import java.time.OffsetDateTime;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Giao diện cổng thanh toán tách khỏi chi tiết VNPAY. */
public interface PaymentGateway {

    PaymentProvider provider();

    boolean isConfigured();

    String createPaymentUrl(CreateUrlCommand command);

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
    final class RefundCommand {
        private final String requestId;
        private final String txnRef;
        private final long amountVnd;
        private final boolean fullRefund;
        private final OffsetDateTime transactionDate;
        private final String createdBy;
        private final String clientIp;
        private final String orderInfo;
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

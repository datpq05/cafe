package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.CreateVnpayRequest;
import com.artisan.cafe.dto.response.VnpayIpnResponse;
import com.artisan.cafe.service.GatewayResultService;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.service.PaymentGateway;
import com.artisan.cafe.service.PaymentGateway.GatewayNotification;
import com.artisan.cafe.service.PaymentGateway.GatewayQueryResult;
import com.artisan.cafe.service.PaymentGateway.QueryCommand;
import com.artisan.cafe.service.PaymentService;
import com.artisan.cafe.service.PublicOrderService;
import com.artisan.cafe.service.impl.PaymentGatewayRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequiredArgsConstructor
@Slf4j
public class VnpayController {

    private final PaymentService payments;
    private final PublicOrderService publicOrders;
    private final PaymentGatewayRegistry registry;
    private final GatewayResultService gatewayResults;
    private final IdempotencyService idempotency;
    private final AppProperties props;

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/api/pos/orders/{id}/vnpay")
    public ResponseEntity<?> createPos(IdempotencyRequest key, @PathVariable long id,
                                       @Valid @RequestBody(required = false) CreateVnpayRequest request,
                                       HttpServletRequest http) throws Throwable {
        return idempotency.execute(key, payments::requirePayment,
                () -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(payments.createPosVnpay(id, request, http.getRemoteAddr())));
    }

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/api/public/orders/{guestToken}/vnpay")
    public ResponseEntity<?> createPublic(IdempotencyRequest key, @PathVariable UUID guestToken,
                                          HttpServletRequest http) throws Throwable {
        return idempotency.execute(key, () -> publicOrders.requireGuestToken(guestToken),
                () -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(payments.createPublicVnpay(guestToken, http.getRemoteAddr())));
    }

    @GetMapping("/api/public/vnpay/ipn")
    public VnpayIpnResponse ipn(@RequestParam Map<String, String> params) {
        try {
            return gatewayResults.handleIpn(params);
        } catch (RuntimeException e) {
            log.warn("Lỗi tạm thời khi xử lý IPN VNPAY: {}", e.getMessage());
            return new VnpayIpnResponse("99", "Unknown error");
        }
    }

    /** Thành công chỉ tin tra cứu, trừ khi bật rõ cờ local và tra cứu không kết luận được. */
    @GetMapping("/api/public/vnpay/return")
    public ResponseEntity<Void> vnpayReturn(@RequestParam Map<String, String> params, HttpServletRequest http) {
        PaymentGateway gateway = registry.get(PaymentProvider.VNPAY);
        GatewayNotification callback = gateway.parseCallback(params);
        if (!callback.isSignatureValid()) {
            gatewayResults.recordRejectedEvent(PaymentProvider.VNPAY, GatewayEventKind.RETURN,
                    callback.getTxnRef(), null, false, callback.getResponseCode(), callback.getRawPayload());
            return redirectResult(null, callback.getTxnRef(), "INVALID_SIGNATURE");
        }
        var metaOpt = gatewayResults.findTxnMetadata(callback.getTxnRef());
        if (metaOpt.isEmpty() || metaOpt.get().getProvider() != PaymentProvider.VNPAY) {
            gatewayResults.recordRejectedEvent(PaymentProvider.VNPAY, GatewayEventKind.RETURN,
                    callback.getTxnRef(), metaOpt.map(GatewayResultService.TxnMetadata::getPaymentId).orElse(null),
                    true, callback.getResponseCode(), callback.getRawPayload());
            return redirectResult(null, callback.getTxnRef(), "NOT_FOUND");
        }
        var meta = metaOpt.get();
        if (callback.isDefinitiveFailure()) {
            String outcome = gatewayResults.applySignedFailure(PaymentProvider.VNPAY, GatewayEventKind.RETURN, callback);
            return redirectResult(meta.getOrderCode(), meta.getTxnRef(), outcome);
        }
        GatewayQueryResult queried;
        try {
            queried = gateway.queryTransaction(new QueryCommand(
                    UUID.randomUUID().toString().replace("-", ""),
                    meta.getTxnRef(),
                    meta.getCreatedAt(),
                    http.getRemoteAddr(),
                    "Tra cuu don " + meta.getOrderCode()));
        } catch (RuntimeException ex) {
            if (props.getVnpay().isTrustSignedReturn() && callback.isSuccess()) {
                return redirectResult(meta.getOrderCode(), meta.getTxnRef(),
                        gatewayResults.applyTrustedSignedVnpayReturn(callback));
            }
            gatewayResults.recordQueryUncertain(PaymentProvider.VNPAY, GatewayEventKind.RETURN,
                    meta.getTxnRef(), meta.getPaymentId());
            return redirectResult(meta.getOrderCode(), meta.getTxnRef(), "PENDING");
        }

        Map<String, String> rawCopy = new LinkedHashMap<>(params);
        if (props.getVnpay().isTrustSignedReturn() && callback.isSuccess()
                && !queried.isSignatureValid()) {
            return redirectResult(meta.getOrderCode(), meta.getTxnRef(),
                    gatewayResults.applyTrustedSignedVnpayReturn(callback));
        }
        String outcome = gatewayResults.applyQueryResult(
                PaymentProvider.VNPAY, GatewayEventKind.RETURN, meta.getTxnRef(), queried, rawCopy);
        return redirectResult(meta.getOrderCode(), meta.getTxnRef(),
                "NEEDS_REVIEW".equals(outcome) || "INVALID_SIGNATURE".equals(outcome) ? "PENDING" : outcome);
    }

    private ResponseEntity<Void> redirectResult(String orderCode, String txnRef, String status) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(props.getVnpay().getFeReturnUrl())
                .queryParam("provider", PaymentProvider.VNPAY.name())
                .queryParam("status", status);
        if (orderCode != null && !orderCode.isBlank()) {
            builder.queryParam("orderCode", orderCode);
        }
        if (txnRef != null && !txnRef.isBlank()) {
            builder.queryParam("txnRef", txnRef);
        }
        URI location = builder.build(true).toUri();
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, location.toString())
                .build();
    }
}

package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.CreateVnpayRequest;
import com.artisan.cafe.dto.response.PaymentGatewayInfoResponse;
import com.artisan.cafe.service.GatewayResultService;
import com.artisan.cafe.service.GatewayResultService.MomoIpnStatus;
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
import java.util.List;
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
public class MomoController {

    private final PaymentService payments;
    private final PublicOrderService publicOrders;
    private final PaymentGatewayRegistry registry;
    private final GatewayResultService gatewayResults;
    private final IdempotencyService idempotency;
    private final AppProperties props;

    @GetMapping("/api/public/payment-gateways")
    public List<PaymentGatewayInfoResponse> availableGateways() {
        return payments.availableGateways();
    }

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/api/pos/orders/{id}/momo")
    public ResponseEntity<?> createPos(IdempotencyRequest key, @PathVariable long id,
                                       @Valid @RequestBody(required = false) CreateVnpayRequest request,
                                       HttpServletRequest http) throws Throwable {
        return idempotency.execute(key, payments::requirePayment,
                () -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(payments.createPosMomo(id, request, http.getRemoteAddr())));
    }

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/api/public/orders/{guestToken}/momo")
    public ResponseEntity<?> createPublic(IdempotencyRequest key, @PathVariable UUID guestToken,
                                          HttpServletRequest http) throws Throwable {
        return idempotency.execute(key, () -> publicOrders.requireGuestToken(guestToken),
                () -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(payments.createPublicMomo(guestToken, http.getRemoteAddr())));
    }

    @PostMapping("/api/public/momo/ipn")
    public ResponseEntity<Void> ipn(@RequestBody Map<String, Object> body) {
        try {
            MomoIpnStatus status = gatewayResults.handleMomoIpn(body);
            if (status == MomoIpnStatus.APPLIED || status == MomoIpnStatus.DUPLICATE) {
                return ResponseEntity.noContent().build();
            }
            return ResponseEntity.badRequest().build();
        } catch (RuntimeException e) {
            log.warn("Lỗi tạm thời khi xử lý IPN MoMo: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /** Chỉ nhận thất bại chắc chắn đã ký; thành công vẫn cần tra cứu ngoài transaction. */
    @GetMapping("/api/public/momo/return")
    public ResponseEntity<Void> momoReturn(@RequestParam Map<String, String> params, HttpServletRequest http) {
        PaymentGateway gateway = registry.get(PaymentProvider.MOMO);
        GatewayNotification callback = gateway.parseCallback(params);
        if (!callback.isSignatureValid()) {
            gatewayResults.recordRejectedEvent(PaymentProvider.MOMO, GatewayEventKind.RETURN,
                    callback.getTxnRef(), null, false, callback.getResponseCode(), callback.getRawPayload());
            return redirectResult(null, callback.getTxnRef(), "INVALID_SIGNATURE");
        }
        var metaOpt = gatewayResults.findTxnMetadata(callback.getTxnRef());
        if (metaOpt.isEmpty() || metaOpt.get().getProvider() != PaymentProvider.MOMO) {
            gatewayResults.recordRejectedEvent(PaymentProvider.MOMO, GatewayEventKind.RETURN,
                    callback.getTxnRef(), metaOpt.map(GatewayResultService.TxnMetadata::getPaymentId).orElse(null),
                    true, callback.getResponseCode(), callback.getRawPayload());
            return redirectResult(null, callback.getTxnRef(), "NOT_FOUND");
        }
        var meta = metaOpt.get();
        if (callback.isDefinitiveFailure()) {
            String outcome = gatewayResults.applySignedFailure(PaymentProvider.MOMO, GatewayEventKind.RETURN, callback);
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
            gatewayResults.recordQueryUncertain(PaymentProvider.MOMO, GatewayEventKind.RETURN,
                    meta.getTxnRef(), meta.getPaymentId());
            return redirectResult(meta.getOrderCode(), meta.getTxnRef(), "PENDING");
        }

        Map<String, String> rawCopy = new LinkedHashMap<>(params);
        String outcome = gatewayResults.applyQueryResult(
                PaymentProvider.MOMO, GatewayEventKind.RETURN, meta.getTxnRef(), queried, rawCopy);
        return redirectResult(meta.getOrderCode(), meta.getTxnRef(),
                "NEEDS_REVIEW".equals(outcome) || "INVALID_SIGNATURE".equals(outcome) ? "PENDING" : outcome);
    }

    private ResponseEntity<Void> redirectResult(String orderCode, String txnRef, String status) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(props.getMomo().getFeReturnUrl())
                .queryParam("provider", PaymentProvider.MOMO.name())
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

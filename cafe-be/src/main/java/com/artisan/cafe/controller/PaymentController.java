package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.CreatePaymentRequest;
import com.artisan.cafe.dto.request.ManualDiscountRequest;
import com.artisan.cafe.dto.request.RefundRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.PaymentResponse;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.service.PaymentService;
import com.artisan.cafe.service.RefundService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pos")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService service;
    private final RefundService refundService;
    private final IdempotencyService idempotency;

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/orders/{id}/payments")
    public ResponseEntity<?> collect(IdempotencyRequest key, @PathVariable long id,
                                     @Valid @RequestBody CreatePaymentRequest request) throws Throwable {
        return idempotency.execute(key, service::requirePayment,
                () -> ResponseEntity.status(HttpStatus.CREATED).body(service.collect(id, request)));
    }

    @PostMapping("/payments/{id}/cancel")
    public PaymentResponse cancelPending(@PathVariable long id, HttpServletRequest http) {
        return service.cancelPending(id, http.getRemoteAddr());
    }

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/payments/{id}/refunds")
    public ResponseEntity<?> refund(IdempotencyRequest key, @PathVariable long id,
                                    @Valid @RequestBody RefundRequest request,
                                    HttpServletRequest http) throws Throwable {
        return idempotency.execute(key, () -> {
                    service.requirePayment();
                    CurrentUser.requirePermission("ORDER_REFUND");
                },
                () -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(refundService.refund(id, request, http.getRemoteAddr())));
    }

    @PostMapping("/orders/{id}/discounts/manual")
    public OrderResponse addManualDiscount(@PathVariable long id, @Valid @RequestBody ManualDiscountRequest request) {
        return service.addManualDiscount(id, request);
    }

    @DeleteMapping("/orders/{id}/discounts/manual")
    public OrderResponse removeManualDiscount(@PathVariable long id) {
        return service.removeManualDiscount(id);
    }
}

package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.CreatePaymentRequest;
import com.artisan.cafe.dto.request.CreateVnpayRequest;
import com.artisan.cafe.dto.request.ManualDiscountRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.PaymentResponse;
import com.artisan.cafe.dto.response.VnpayCreateResponse;
import java.util.UUID;

public interface PaymentService {

    void requirePayment();

    PaymentResponse collect(long orderId, CreatePaymentRequest request);

    VnpayCreateResponse createPosVnpay(long orderId, CreateVnpayRequest request, String clientIp);

    VnpayCreateResponse createPublicVnpay(UUID guestToken, String clientIp);

    PaymentResponse cancelPending(long paymentId, String clientIp);

    OrderResponse addManualDiscount(long orderId, ManualDiscountRequest request);

    OrderResponse removeManualDiscount(long orderId);
}

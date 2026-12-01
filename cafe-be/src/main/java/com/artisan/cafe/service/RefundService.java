package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.RefundRequest;
import com.artisan.cafe.dto.response.PaymentRefundResponse;

public interface RefundService {

    PaymentRefundResponse refund(long paymentId, RefundRequest request, String clientIp);
}

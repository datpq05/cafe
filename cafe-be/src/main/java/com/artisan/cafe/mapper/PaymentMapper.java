package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.PaymentRefundResponse;
import com.artisan.cafe.dto.response.PaymentResponse;
import com.artisan.cafe.dto.response.PaymentReviewEventResponse;
import com.artisan.cafe.model.Payment;
import com.artisan.cafe.model.PaymentGatewayEvent;
import com.artisan.cafe.model.PaymentRefund;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface PaymentMapper {

    @Mapping(target = "orderStatus", ignore = true)
    @Mapping(target = "orderPaymentStatus", ignore = true)
    @Mapping(target = "refunds", ignore = true)
    PaymentResponse toResponse(Payment payment);

    PaymentRefundResponse toRefundResponse(PaymentRefund refund);

    List<PaymentRefundResponse> toRefundResponses(List<PaymentRefund> refunds);

    PaymentReviewEventResponse toReviewResponse(PaymentGatewayEvent event);

    List<PaymentReviewEventResponse> toReviewResponses(List<PaymentGatewayEvent> events);
}

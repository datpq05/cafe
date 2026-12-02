package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** Chỉ gồm thông tin khách được xem; timeline không chứa mã hoặc danh tính người xử lý. */
@Getter
@Setter
public class PublicOrderResponse {

    private UUID guestToken;
    private String code;
    private OrderChannel channel;
    private OrderSource source;
    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private String tableCode;
    private Integer queueNumber;
    private long ordersAhead;
    private OffsetDateTime pickupAt;
    private String cupName;
    private long estimatedWaitMinutes;
    private long estimatedPoints;
    private List<TrackingStepResponse> timeline = new ArrayList<>();
    private long subtotal;
    private long discountAmount;
    private long total;
    private OffsetDateTime createdAt;
    private List<PublicOrderItemResponse> items = new ArrayList<>();
}

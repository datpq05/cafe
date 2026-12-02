package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderSummaryResponse {

    private Long id;
    private String code;
    private OrderChannel channel;
    private OrderSource source;
    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private Long tableId;
    private String tableCode;
    private Integer queueNumber;
    private Long customerId;
    private String guestName;
    private String cupName;
    private OffsetDateTime pickupAt;
    private long subtotal;
    private long discountAmount;
    private long total;
    private OffsetDateTime createdAt;
}

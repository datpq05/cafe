package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TableOrderResponse {

    private long id;
    private String code;
    private OrderChannel channel;
    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private long total;
}

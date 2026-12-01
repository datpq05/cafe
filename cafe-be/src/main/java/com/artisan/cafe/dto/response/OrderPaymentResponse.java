package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderPaymentResponse {

    private long id;
    private String method;
    private long amount;
    private String status;
    private OffsetDateTime paidAt;
}

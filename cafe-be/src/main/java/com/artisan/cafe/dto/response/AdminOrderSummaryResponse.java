package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Data;

@Data
public class AdminOrderSummaryResponse {

    private long id;
    private String code;
    private LocalDate businessDate;
    private String channel;
    private String source;
    private String status;
    private String paymentStatus;
    private long subtotal;
    private long discountAmount;
    private long pointsDiscount;
    private long total;
    private long refunded;
    private long netRevenue;
    private String cashierName;
    private OffsetDateTime createdAt;
}

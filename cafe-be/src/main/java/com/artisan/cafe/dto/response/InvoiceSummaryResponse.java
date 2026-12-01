package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceSummaryResponse {

    private long orderId;
    private String orderCode;
    private LocalDate businessDate;
    private OrderChannel channel;
    private String tableCode;
    private String guestName;
    private String guestPhone;
    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private long total;
    private long paidTotal;
    private long refundedTotal;
    private OffsetDateTime createdAt;
    private OffsetDateTime completedAt;
}

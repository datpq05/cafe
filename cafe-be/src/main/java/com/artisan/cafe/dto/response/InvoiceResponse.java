package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderSource;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InvoiceResponse {

    private long orderId;
    private String orderCode;
    private LocalDate businessDate;
    private OrderChannel channel;
    private OrderSource source;
    private String tableCode;
    private Integer queueNumber;
    private String guestName;
    private String guestPhone;
    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private long subtotal;
    private long discountAmount;
    private long pointsUsed;
    private long pointsDiscount;
    private long total;
    private long paidTotal;
    private long refundedTotal;
    private long netPaidTotal;
    /** Còn phải thu = max(0, total - paidTotal); hoàn tiền sau khi thu không làm tăng số này. */
    private long remainingAmount;
    private OffsetDateTime createdAt;
    private OffsetDateTime completedAt;
    private List<OrderItemResponse> items;
    private List<InvoiceDiscountResponse> discounts;
    private List<PaymentResponse> payments;
}

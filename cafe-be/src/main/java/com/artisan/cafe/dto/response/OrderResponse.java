package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderResponse extends OrderSummaryResponse {

    private LocalDate businessDate;
    private Long parentOrderId;
    private String guestPhone;
    /** Capability theo dõi chỉ được bổ sung ở service khách sau khi kiểm tra sở hữu. */
    private UUID guestToken;
    private String note;
    /** Số tiền VND đã giảm khi đổi điểm. */
    private long pointsDiscount;
    private String cancelReason;
    private OffsetDateTime completedAt;
    private List<OrderItemResponse> items = new ArrayList<>();
    private List<OrderStatusHistoryResponse> history = new ArrayList<>();
    private List<OrderPaymentResponse> payments = new ArrayList<>();
    /** Món có thể thiếu nguyên liệu: POS vẫn bán, chỉ cảnh báo (D05). */
    private List<String> warnings = new ArrayList<>();
}

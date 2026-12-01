package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderStatusHistoryResponse {

    private String oldStatus;
    private String newStatus;
    private Long changedById;
    private String changedByName;
    private Long changedByCustomer;
    private OffsetDateTime changedAt;
}

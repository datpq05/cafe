package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PointsHistoryResponse {

    private Long id;
    private Long customerId;
    private Long orderId;
    private String orderCode;
    private String kind;
    private long points;
    private String reason;
    private Long createdBy;
    private OffsetDateTime createdAt;
}

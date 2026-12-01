package com.artisan.cafe.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockMovementResponse {

    private long id;
    private String kind;
    private BigDecimal quantity;
    private long value;
    private Long orderItemId;
    private Long documentLineId;
    private Long createdBy;
    private OffsetDateTime createdAt;
}

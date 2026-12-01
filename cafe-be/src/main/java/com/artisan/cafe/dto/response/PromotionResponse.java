package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.PromotionKind;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PromotionResponse {

    private long id;
    private String code;
    private String name;
    private PromotionKind kind;
    private Long value;
    private Map<String, Object> rule;
    private Long maxDiscount;
    private long minOrder;
    private Long minTierId;
    private boolean forDineIn;
    private boolean forTakeaway;
    private boolean stackable;
    private OffsetDateTime startsAt;
    private OffsetDateTime endsAt;
    private List<Integer> weekdays;
    private LocalTime timeFrom;
    private LocalTime timeTo;
    private Integer usageLimit;
    private Integer perCustomerLimit;
    private int usedCount;
    private boolean active;
    private List<Long> productIds;
    private List<Long> categoryIds;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}

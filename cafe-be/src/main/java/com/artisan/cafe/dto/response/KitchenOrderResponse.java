package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.OrderChannel;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class KitchenOrderResponse {

    private long orderId;
    private String code;
    private OrderChannel channel;
    private String tableCode;
    private Integer queueNumber;
    private String cupName;
    private OffsetDateTime pickupAt;
    private boolean overdue;
    private OffsetDateTime createdAt;
    private List<KitchenItemResponse> items = new ArrayList<>();
}

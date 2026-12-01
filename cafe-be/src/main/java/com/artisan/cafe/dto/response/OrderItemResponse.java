package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.KitchenStatus;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderItemResponse {

    private Long id;
    private Long variantId;
    private String productName;
    private String variantName;
    private String station;
    private int quantity;
    private long basePrice;
    private long optionsPrice;
    private long lineTotal;
    private KitchenStatus kitchenStatus;
    private String note;
    private List<OrderItemOptionResponse> options;
}

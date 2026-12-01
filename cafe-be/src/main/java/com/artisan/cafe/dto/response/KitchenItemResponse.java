package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.KitchenStatus;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class KitchenItemResponse {

    private long id;
    private String productName;
    private String variantName;
    private int quantity;
    private String station;
    private KitchenStatus kitchenStatus;
    private String note;
    private String options;
}

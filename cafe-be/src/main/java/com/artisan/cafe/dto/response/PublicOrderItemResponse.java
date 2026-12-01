package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.KitchenStatus;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** Dòng món khách được xem; không có mã dòng, mã biến thể hay quầy nội bộ. */
@Getter
@Setter
public class PublicOrderItemResponse {

    private String productName;
    private String variantName;
    private int quantity;
    private long basePrice;
    private long optionsPrice;
    private long lineTotal;
    private KitchenStatus kitchenStatus;
    private String note;
    private List<PublicOrderItemOptionResponse> options;
}

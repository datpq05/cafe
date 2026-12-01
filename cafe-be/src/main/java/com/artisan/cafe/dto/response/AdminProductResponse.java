package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.ProductStatus;
import com.artisan.cafe.common.enums.Station;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminProductResponse {

    private long id;
    private long categoryId;
    private String categoryName;
    private String sku;
    private String name;
    private String description;
    private String imageUrl;
    private Integer calories;
    private String badge;
    private Station station;
    private ProductStatus status;
    private boolean sellDineIn;
    private boolean sellTakeaway;
    private boolean autoSoldOut;
    private LocalTime availableFrom;
    private LocalTime availableTo;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private List<AdminVariantResponse> variants;
    private List<Long> optionGroupIds;
}

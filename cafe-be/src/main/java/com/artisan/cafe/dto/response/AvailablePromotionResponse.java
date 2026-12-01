package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AvailablePromotionResponse {

    private Long id;
    private String code;
    private String name;
    private String kind;
    private boolean stackable;
    private long estimatedDiscount;
    private boolean best;
}

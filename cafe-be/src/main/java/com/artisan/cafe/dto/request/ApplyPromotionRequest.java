package com.artisan.cafe.dto.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ApplyPromotionRequest {

    private String code;
    private Long promotionId;
}

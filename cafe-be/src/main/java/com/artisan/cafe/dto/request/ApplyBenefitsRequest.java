package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Positive;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ApplyBenefitsRequest {
    private String promotionCode;
    @Positive
    private Long promotionId;
    private boolean automaticPromotion;
    @Positive
    private Long points;
    private UUID voucherCode;
}

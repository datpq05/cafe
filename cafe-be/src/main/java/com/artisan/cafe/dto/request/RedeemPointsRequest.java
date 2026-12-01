package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RedeemPointsRequest {

    @Positive
    private long points;
}

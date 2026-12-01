package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateReviewRequest {

    @NotNull
    private Long orderId;
    @NotNull
    private Long productId;
    @Min(1)
    @Max(5)
    private int rating;
    private String comment;
}

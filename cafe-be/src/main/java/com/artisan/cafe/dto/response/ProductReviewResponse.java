package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductReviewResponse {

    private Long id;
    private Long productId;
    private Long orderId;
    private int rating;
    private String comment;
    private OffsetDateTime createdAt;
}

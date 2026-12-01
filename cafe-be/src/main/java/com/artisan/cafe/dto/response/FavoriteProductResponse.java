package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class FavoriteProductResponse {

    private Long productId;
    private String sku;
    private String name;
    private String imageUrl;
    private String status;
    private OffsetDateTime createdAt;
}

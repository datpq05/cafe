package com.artisan.cafe.menu.dto;

import com.artisan.cafe.menu.ProductStatus;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductResponse {

    private Long id;
    private String sku;
    private String name;
    private String description;
    private String imageUrl;
    private String badge;
    private ProductStatus status;
    private Long categoryId;
    private String categoryName;
    private List<VariantResponse> variants;
}

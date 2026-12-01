package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VariantRecipeResponse {

    private long variantId;
    private long productId;
    private String productName;
    private String variantName;
    private long price;
    private long dineInCost;
    private long takeawayCost;
    private List<RecipeItemResponse> items;
}

package com.artisan.cafe.dto.response;

import java.math.BigDecimal;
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
    private BigDecimal dineInCostPercent;
    private BigDecimal takeawayCostPercent;
    private long dineInGrossProfit;
    private long takeawayGrossProfit;
    private List<RecipeItemResponse> items;
}

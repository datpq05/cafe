package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.IngredientUnit;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class IngredientSuggestionResponse {

    private long ingredientId;
    private String code;
    private String name;
    private IngredientUnit unit;
    private BigDecimal onHand;
    private BigDecimal minStock;
    private BigDecimal usage7d;
    private BigDecimal neededBaseQty;
    private Long purchaseUnitId;
    private String purchaseUnitName;
    private BigDecimal purchaseFactor;
    private BigDecimal suggestedPurchaseQty;
}

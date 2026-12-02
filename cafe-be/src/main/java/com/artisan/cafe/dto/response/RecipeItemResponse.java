package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.RecipeAppliesTo;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RecipeItemResponse {

    private long id;
    private long ingredientId;
    private String ingredientCode;
    private String ingredientName;
    private String unit;
    private BigDecimal quantity;
    private RecipeAppliesTo appliesTo;
    /** Đơn giá nhập gần nhất tính theo đơn vị kho; có thể lẻ dưới 1 VND. */
    private BigDecimal lastUnitCost;
    private long lineCost;
}

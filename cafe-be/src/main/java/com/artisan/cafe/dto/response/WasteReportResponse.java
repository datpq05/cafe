package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.IngredientUnit;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class WasteReportResponse {

    private long ingredientId;
    private String code;
    private String name;
    private IngredientUnit unit;
    private BigDecimal wasteLimitPercent;
    private BigDecimal wasteQty;
    private long wasteValue;
    private BigDecimal countShortageQty;
    private long countShortageValue;
    private BigDecimal salesUsedQty;
    private BigDecimal lossPercent;
    private boolean overLimit;
}

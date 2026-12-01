package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.IngredientUnit;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockDocumentLineResponse {

    private long id;
    private long ingredientId;
    private String ingredientCode;
    private String ingredientName;
    private IngredientUnit unit;
    private Long purchaseUnitId;
    private String purchaseUnitName;
    private BigDecimal purchaseFactor;
    private BigDecimal quantity;
    private Long unitPrice;
    private Long lineAmount;
    private String lotCode;
    private LocalDate expiresOn;
    private BigDecimal systemQuantity;
    private BigDecimal actualQuantity;
    private String reason;
}

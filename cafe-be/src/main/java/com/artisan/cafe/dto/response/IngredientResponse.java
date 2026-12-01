package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.IngredientKind;
import com.artisan.cafe.common.enums.IngredientUnit;
import com.artisan.cafe.common.enums.StockState;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class IngredientResponse {

    private long id;
    private String code;
    private String name;
    private IngredientKind kind;
    private IngredientUnit unit;
    private BigDecimal onHand;
    private long stockValue;
    private BigDecimal lastUnitCost;
    private BigDecimal unitCost;
    private BigDecimal minStock;
    private BigDecimal wasteLimitPercent;
    private boolean active;
    private LocalDate nextExpiry;
    private StockState stockState;
    private List<PurchaseUnitResponse> purchaseUnits;
}

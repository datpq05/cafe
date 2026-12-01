package com.artisan.cafe.dto.response;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class IngredientMovementHistoryResponse {

    private final PageResponse<StockMovementResponse> items;
    private final BigDecimal totalQuantity;
    private final long totalValue;
    private final BigDecimal currentOnHand;
    private final long currentStockValue;
}

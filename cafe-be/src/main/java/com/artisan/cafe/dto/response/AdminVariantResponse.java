package com.artisan.cafe.dto.response;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminVariantResponse {

    private long id;
    private String name;
    private long price;
    private boolean active;
    private long dineInCost;
    private long takeawayCost;
    private BigDecimal dineInCostPercent;
    private BigDecimal takeawayCostPercent;
}

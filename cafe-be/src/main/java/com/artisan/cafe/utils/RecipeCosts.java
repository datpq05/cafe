package com.artisan.cafe.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class RecipeCosts {
    private RecipeCosts() {
    }

    /** Định lượng × giá nhập cuối, làm tròn HALF_UP từng dòng về đồng. */
    public static long line(BigDecimal quantity, BigDecimal lastUnitCost) {
        return quantity.multiply(lastUnitCost).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}

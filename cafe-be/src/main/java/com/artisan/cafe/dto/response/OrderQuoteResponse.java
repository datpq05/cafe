package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class OrderQuoteResponse {

    private final List<Line> items;
    private final long subtotal;
    private final long promotionDiscount;
    private final long pointsDiscount;
    private final long total;
    private final List<String> warnings;

    @Getter
    @AllArgsConstructor
    public static class Line {
        private final long variantId;
        private final int quantity;
        private final long unitPrice;
        private final long lineTotal;
    }
}

package com.artisan.cafe;

import com.artisan.cafe.common.enums.PromotionKind;
import com.artisan.cafe.utils.DiscountCalculator;
import com.artisan.cafe.utils.DiscountCalculator.OrderLineInput;
import com.artisan.cafe.utils.DiscountCalculator.PromotionSpec;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DiscountCalculatorTests {

    @Test
    void tinhDungCaSauLoaiKhuyenMaiVaChanTran() {
        List<OrderLineInput> items = List.of(
                new OrderLineInput(101L, 1L, 10L, 2, 55000L, 7000L, List.of(7000L)), // Latte + Trân châu (62k x 2 = 124k)
                new OrderLineInput(201L, 2L, 20L, 1, 42000L, 0L, List.of())           // Bánh (42k)
        );
        // Tổng = 166.000đ

        // 1. PERCENT (làm tròn xuống, áp riêng nhóm Cà phê cat 10 -> 124.000 * 15 / 100 = 18.600)
        PromotionSpec pct = new PromotionSpec(PromotionKind.PERCENT, 15L, Map.of(), null, 0L, Set.of(), Set.of(10L));
        assertThat(DiscountCalculator.calculate(pct, items)).isEqualTo(18600L);

        // Chặn trần maxDiscount = 15.000
        PromotionSpec pctCapped = new PromotionSpec(PromotionKind.PERCENT, 15L, Map.of(), 15000L, 0L, Set.of(), Set.of(10L));
        assertThat(DiscountCalculator.calculate(pctCapped, items)).isEqualTo(15000L);

        // 2. FIXED
        PromotionSpec fixed = new PromotionSpec(PromotionKind.FIXED, 20000L, Map.of(), null, 100000L, Set.of(), Set.of());
        assertThat(DiscountCalculator.calculate(fixed, items)).isEqualTo(20000L);
        PromotionSpec fixedNotMet = new PromotionSpec(PromotionKind.FIXED, 20000L, Map.of(), null, 200000L, Set.of(), Set.of());
        assertThat(DiscountCalculator.calculate(fixedNotMet, items)).isZero();

        // 3. BUY_X_GET_Y: mua 2 tặng 1 trên cả đơn -> 3 món (62k, 62k, 42k) -> giảm 42.000đ
        PromotionSpec buy2Get1 = new PromotionSpec(
                PromotionKind.BUY_X_GET_Y, null, Map.of("buy", 2, "get", 1), null, 0L, Set.of(), Set.of());
        assertThat(DiscountCalculator.calculate(buy2Get1, items)).isEqualTo(42000L);

        // 4. FREE_TOPPING: tối đa 1 -> 7.000đ; đơn không có topping -> 0đ
        PromotionSpec freeTop = new PromotionSpec(
                PromotionKind.FREE_TOPPING, null, Map.of("max", 1), null, 0L, Set.of(), Set.of());
        assertThat(DiscountCalculator.calculate(freeTop, items)).isEqualTo(7000L);
        assertThat(DiscountCalculator.calculate(freeTop, List.of(
                new OrderLineInput(201L, 2L, 20L, 1, 42000L, 0L, List.of())))).isZero();

        // 5. FREE_DRINK: rẻ nhất không gồm topping -> Bánh 42k vs Latte base 55k -> 42.000đ
        PromotionSpec freeDrink = new PromotionSpec(
                PromotionKind.FREE_DRINK, null, Map.of("max", 1), null, 0L, Set.of(), Set.of());
        assertThat(DiscountCalculator.calculate(freeDrink, items)).isEqualTo(42000L);

        // 6. COMBO: Latte (62k) + Bánh (42k) giá 89.000đ -> giảm (62k + 42k) - 89k = 15.000đ
        PromotionSpec combo = new PromotionSpec(
                PromotionKind.COMBO, null, Map.of("price", 89000L, "groups", List.of(List.of(101L), List.of(201L))),
                null, 0L, Set.of(), Set.of());
        assertThat(DiscountCalculator.calculate(combo, items)).isEqualTo(15000L);
    }
}

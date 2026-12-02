package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReviewR2Tests extends OrderTestBase {
    @Test
    void cartStockCountsAllLinesQuantitiesOptionsAndScale() throws Exception {
        long product = fixtures.product(fixtures.category(Fixtures.unique("R2")), Fixtures.unique("R2"), Fixtures.unique("Cà phê"));
        long variant = fixtures.variant(product, "M", 1000);
        long ing = fixtures.ingredient(Fixtures.unique("CF"), Fixtures.unique("Cà phê"), "RAW", "g");
        fixtures.recipe(variant, ing, new BigDecimal("18"), "ALL");
        long group = fixtures.optionGroup(Fixtures.unique("Topping"), "TOPPING", 0, 2);
        fixtures.attachOptionGroup(product, group);
        long topping = fixtures.optionValue(group, "Thêm", 0);
        long scale = fixtures.optionValue(group, "Nửa", 0);
        fixtures.optionRecipe(topping, ing, new BigDecimal("3"));
        fixtures.optionScale(scale, ing, 50);
        fixtures.receiveStock(cashierId, fixtures.supplier(Fixtures.unique("NCC")), ing, null, new BigDecimal("20"), 1);
        send("/api/public/quote", null, takeaway(line(variant, 1)), null).andExpect(status().isOk());
        var cart = takeaway(line(variant, 1), line(variant, 1));
        send("/api/public/quote", null, cart, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_UNAVAILABLE"));
        send("/api/public/orders", null, withGuestPhone(cart), UUID.randomUUID()).andExpect(status().isConflict());
        create(cashier, cart).andExpect(status().isCreated()).andExpect(jsonPath("$.warnings[0]").exists());
        cart.put("pos", true);
        send("/api/public/quote", cashier, cart, null).andExpect(status().isOk()).andExpect(jsonPath("$.warnings[0]").exists());
        send("/api/public/quote", null, takeaway(line(variant, 1, topping)), null).andExpect(status().isConflict());
        send("/api/public/quote", null, takeaway(line(variant, 2, scale)), null).andExpect(status().isOk());
    }

    @Test
    void moneyOverflowIsRejectedEquallyAndPercentageDoesNotOverflow() throws Exception {
        long product = fixtures.product(fixtures.category(Fixtures.unique("R2")), Fixtures.unique("R2"), Fixtures.unique("Giá lớn"));
        long variant = fixtures.variant(product, "M", Long.MAX_VALUE / 2 + 1);
        var cart = takeaway(line(variant, 2));
        send("/api/public/quote", null, cart, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        send("/api/public/orders", null, withGuestPhone(cart), UUID.randomUUID()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        create(cashier, cart).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        var twoLines = takeaway(line(variant, 1), line(variant, 1));
        send("/api/public/quote", null, twoLines, null).andExpect(status().isBadRequest());
        send("/api/public/orders", null, withGuestPhone(twoLines), UUID.randomUUID()).andExpect(status().isBadRequest());
        long group = fixtures.optionGroup(Fixtures.unique("R2"), "TOPPING", 0, 1);
        fixtures.attachOptionGroup(product, group);
        long expensive = fixtures.optionValue(group, "Lớn", Long.MAX_VALUE);
        var optionCart = takeaway(line(variant, 1, expensive));
        send("/api/public/quote", null, optionCart, null).andExpect(status().isBadRequest());
        send("/api/public/orders", null, withGuestPhone(optionCart), UUID.randomUUID()).andExpect(status().isBadRequest());
        String code = Fixtures.unique("PROMO");
        owner.sql("""
                INSERT INTO promotions (name, code, kind, value, starts_at, ends_at)
                VALUES (:code, :code, 'PERCENT', 15, now() - interval '1 day', now() + interval '1 day')
                """).param("code", code).update();
        var one = takeaway(line(variant, 1));
        one.put("promotionCode", code);
        long expected = BigDecimal.valueOf(Long.MAX_VALUE / 2 + 1).multiply(new BigDecimal("0.15")).longValue();
        send("/api/public/quote", null, one, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.promotionDiscount").value(expected));
        send("/api/public/orders", null, withGuestPhone(one), UUID.randomUUID()).andExpect(status().isCreated());
    }

    private static Map<String, Object> withGuestPhone(Map<String, Object> body) {
        var copy = new java.util.LinkedHashMap<>(body);
        copy.put("guestPhone", "0900000005");
        return copy;
    }

    @Test
    void productAndRecipeUseSameRoundedLastCost() throws Exception {
        String username = Fixtures.unique("manager");
        fixtures.employee(Fixtures.unique("M"), username, PASSWORD, null, "MANAGER");
        String manager = fixtures.token(username, PASSWORD);
        long category = fixtures.category(Fixtures.unique("R2"));
        long product = fixtures.product(category, Fixtures.unique("R2"), Fixtures.unique("Món"));
        long variant = fixtures.variant(product, "M", 100);
        for (int i = 0; i < 2; i++) {
            long ing = fixtures.ingredient(Fixtures.unique("I"), Fixtures.unique("Nguyên liệu"), "RAW", "g");
            fixtures.receiveStock(cashierId, fixtures.supplier(Fixtures.unique("NCC")), ing, null, BigDecimal.ONE, 1);
            fixtures.recipe(variant, ing, new BigDecimal("0.5"), "ALL");
        }
        var recipe = tree(mvc.perform(get("/api/admin/variants/" + variant + "/recipe").header("Authorization", manager))
                .andExpect(status().isOk()));
        var detail = tree(mvc.perform(get("/api/admin/products/" + product).header("Authorization", manager))
                .andExpect(status().isOk()));
        var list = tree(mvc.perform(get("/api/admin/products").param("categoryId", Long.toString(category))
                .header("Authorization", manager)).andExpect(status().isOk()));
        assertThat(recipe.path("dineInCost").asLong()).isEqualTo(2);
        assertThat(detail.path("variants").get(0).path("dineInCost").asLong()).isEqualTo(2);
        assertThat(list.path("items").get(0).path("variants").get(0).path("dineInCost").asLong()).isEqualTo(2);
    }
}

package com.artisan.cafe.repository;

import com.artisan.cafe.utils.RecipeCosts;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProductAdminReader {

    private final JdbcClient jdbc;

    public boolean hasOrderItems(long productId) {
        return jdbc.sql("""
                SELECT EXISTS (
                  SELECT 1 FROM order_items i JOIN product_variants v ON v.id = i.variant_id WHERE v.product_id = :pid
                )
                """)
                .param("pid", productId)
                .query(Boolean.class)
                .single();
    }

    public Map<Long, VariantCostRow> findVariantCosts(Collection<Long> variantIds) {
        if (variantIds == null || variantIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, long[]> sums = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT r.variant_id, r.quantity, r.applies_to, i.last_unit_cost
                FROM recipe_items r JOIN ingredients i ON i.id = r.ingredient_id
                WHERE r.variant_id IN (:ids)
                """)
                .param("ids", variantIds)
                .query(row -> {
                    long[] costs = sums.computeIfAbsent(row.getLong("variant_id"), ignored -> new long[2]);
                    long cost = RecipeCosts.line(row.getBigDecimal("quantity"), row.getBigDecimal("last_unit_cost"));
                    String applies = row.getString("applies_to");
                    if (!"TAKEAWAY".equals(applies)) costs[0] = Math.addExact(costs[0], cost);
                    if (!"DINE_IN".equals(applies)) costs[1] = Math.addExact(costs[1], cost);
                });
        Map<Long, VariantCostRow> map = new LinkedHashMap<>();
        sums.forEach((id, costs) -> map.put(id, new VariantCostRow(id, costs[0], costs[1])));
        return map;
    }

    public List<Long> findOptionGroupIds(long productId) {
        return jdbc.sql("SELECT group_id FROM product_option_groups WHERE product_id = :pid ORDER BY group_id")
                .param("pid", productId)
                .query(Long.class)
                .list();
    }

    public Map<Long, List<Long>> findOptionGroupIdsByProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<Long>> map = new LinkedHashMap<>();
        jdbc.sql("SELECT product_id, group_id FROM product_option_groups WHERE product_id IN (:ids) ORDER BY product_id, group_id")
                .param("ids", productIds)
                .query((row, i) -> {
                    long pid = row.getLong("product_id");
                    long gid = row.getLong("group_id");
                    map.computeIfAbsent(pid, k -> new java.util.ArrayList<>()).add(gid);
                    return null;
                }).list();
        return map;
    }

    public void replaceOptionGroups(long productId, List<Long> groupIds) {
        jdbc.sql("DELETE FROM product_option_groups WHERE product_id = :pid").param("pid", productId).update();
        if (groupIds != null) {
            for (Long gid : groupIds.stream().distinct().toList()) {
                jdbc.sql("INSERT INTO product_option_groups (product_id, group_id) VALUES (:pid, :gid)")
                        .param("pid", productId)
                        .param("gid", gid)
                        .update();
            }
        }
    }

    public void copyOptionGroups(long sourceProductId, long targetProductId) {
        jdbc.sql("""
                INSERT INTO product_option_groups (product_id, group_id)
                SELECT :target, group_id FROM product_option_groups WHERE product_id = :source
                """)
                .param("target", targetProductId)
                .param("source", sourceProductId)
                .update();
    }

    public void copyRecipes(long sourceVariantId, long targetVariantId) {
        jdbc.sql("""
                INSERT INTO recipe_items (variant_id, ingredient_id, quantity, applies_to)
                SELECT :target, ingredient_id, quantity, applies_to
                FROM recipe_items WHERE variant_id = :source
                """)
                .param("target", targetVariantId)
                .param("source", sourceVariantId)
                .update();
    }

    public Map<Long, IngredientCostRow> findIngredients(Collection<Long> ingredientIds) {
        if (ingredientIds == null || ingredientIds.isEmpty()) {
            return Map.of();
        }
        List<IngredientCostRow> rows = jdbc.sql("""
                SELECT id, code, name, unit, last_unit_cost
                FROM ingredients
                WHERE id IN (:ids)
                """)
                .param("ids", ingredientIds)
                .query((row, i) -> new IngredientCostRow(
                        row.getLong("id"),
                        row.getString("code"),
                        row.getString("name"),
                        row.getString("unit"),
                        row.getBigDecimal("last_unit_cost")))
                .list();
        Map<Long, IngredientCostRow> map = new LinkedHashMap<>();
        rows.forEach(r -> map.put(r.getId(), r));
        return map;
    }

    public List<OptionRecipeRow> findOptionRecipes(long optionValueId) {
        return jdbc.sql("""
                SELECT r.ingredient_id, i.code, i.name, i.unit, r.quantity
                FROM option_recipe_items r
                JOIN ingredients i ON i.id = r.ingredient_id
                WHERE r.option_value_id = :id
                ORDER BY r.ingredient_id
                """)
                .param("id", optionValueId)
                .query((row, i) -> new OptionRecipeRow(
                        row.getLong("ingredient_id"),
                        row.getString("code"),
                        row.getString("name"),
                        row.getString("unit"),
                        row.getBigDecimal("quantity")))
                .list();
    }

    public List<OptionScaleRow> findOptionScales(long optionValueId) {
        return jdbc.sql("""
                SELECT s.ingredient_id, i.code, i.name, i.unit, s.percent
                FROM option_scales s
                JOIN ingredients i ON i.id = s.ingredient_id
                WHERE s.option_value_id = :id
                ORDER BY s.ingredient_id
                """)
                .param("id", optionValueId)
                .query((row, i) -> new OptionScaleRow(
                        row.getLong("ingredient_id"),
                        row.getString("code"),
                        row.getString("name"),
                        row.getString("unit"),
                        row.getInt("percent")))
                .list();
    }

    public void replaceOptionRecipes(long optionValueId, List<OptionRecipeInput> items) {
        jdbc.sql("DELETE FROM option_recipe_items WHERE option_value_id = :id")
                .param("id", optionValueId).update();
        if (items != null) {
            for (OptionRecipeInput item : items) {
                jdbc.sql("INSERT INTO option_recipe_items (option_value_id, ingredient_id, quantity) VALUES (:oid, :iid, :qty)")
                        .param("oid", optionValueId)
                        .param("iid", item.getIngredientId())
                        .param("qty", item.getQuantity())
                        .update();
            }
        }
    }

    public void replaceOptionScales(long optionValueId, List<OptionScaleInput> scales) {
        jdbc.sql("DELETE FROM option_scales WHERE option_value_id = :id")
                .param("id", optionValueId).update();
        if (scales != null) {
            for (OptionScaleInput scale : scales) {
                jdbc.sql("INSERT INTO option_scales (option_value_id, ingredient_id, percent) VALUES (:oid, :iid, :pct)")
                        .param("oid", optionValueId)
                        .param("iid", scale.getIngredientId())
                        .param("pct", scale.getPercent())
                        .update();
            }
        }
    }

    public List<Long> findPromotionProductIds(long promotionId) {
        return jdbc.sql("SELECT product_id FROM promotion_products WHERE promotion_id = :id ORDER BY product_id")
                .param("id", promotionId).query(Long.class).list();
    }

    public List<Long> findPromotionCategoryIds(long promotionId) {
        return jdbc.sql("SELECT category_id FROM promotion_categories WHERE promotion_id = :id ORDER BY category_id")
                .param("id", promotionId).query(Long.class).list();
    }

    public void replacePromotionTargets(long promotionId, List<Long> productIds, List<Long> categoryIds) {
        jdbc.sql("DELETE FROM promotion_products WHERE promotion_id = :id").param("id", promotionId).update();
        jdbc.sql("DELETE FROM promotion_categories WHERE promotion_id = :id").param("id", promotionId).update();
        if (productIds != null) {
            for (Long pid : productIds.stream().distinct().toList()) {
                jdbc.sql("INSERT INTO promotion_products (promotion_id, product_id) VALUES (:id, :pid)")
                        .param("id", promotionId).param("pid", pid).update();
            }
        }
        if (categoryIds != null) {
            for (Long cid : categoryIds.stream().distinct().toList()) {
                jdbc.sql("INSERT INTO promotion_categories (promotion_id, category_id) VALUES (:id, :cid)")
                        .param("id", promotionId).param("cid", cid).update();
            }
        }
    }

    @Getter
    @AllArgsConstructor
    public static final class VariantCostRow {
        private final long variantId;
        private final long dineInCost;
        private final long takeawayCost;
    }

    @Getter
    @AllArgsConstructor
    public static final class IngredientCostRow {
        private final long id;
        private final String code;
        private final String name;
        private final String unit;
        private final BigDecimal lastUnitCost;
    }

    @Getter
    @AllArgsConstructor
    public static final class OptionRecipeRow {
        private final long ingredientId;
        private final String ingredientCode;
        private final String ingredientName;
        private final String unit;
        private final BigDecimal quantity;
    }

    @Getter
    @AllArgsConstructor
    public static final class OptionScaleRow {
        private final long ingredientId;
        private final String ingredientCode;
        private final String ingredientName;
        private final String unit;
        private final int percent;
    }

    @Getter
    @AllArgsConstructor
    public static final class OptionRecipeInput {
        private final long ingredientId;
        private final BigDecimal quantity;
    }

    @Getter
    @AllArgsConstructor
    public static final class OptionScaleInput {
        private final long ingredientId;
        private final int percent;
    }
}

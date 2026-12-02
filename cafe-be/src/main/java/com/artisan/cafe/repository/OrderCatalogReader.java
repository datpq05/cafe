package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.OptionGroupKind;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.dto.response.MenuOptionGroupResponse;
import com.artisan.cafe.dto.response.OptionValueResponse;
import com.artisan.cafe.dto.request.OrderItemRequest;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Đọc thực đơn, nhóm tùy chọn và tồn nguyên liệu để kiểm tra dòng món trước khi ghi. */
@Component
@RequiredArgsConstructor
public class OrderCatalogReader {

    private final JdbcClient jdbc;

    public Map<Long, SaleVariant> saleVariants(Collection<Long> variantIds, OrderChannel channel) {
        Map<Long, SaleVariant> found = new HashMap<>();
        jdbc.sql("""
                        SELECT v.id, p.id AS product_id, p.category_id, p.name, v.price,
                               p.status = 'ACTIVE' AND v.is_active AND c.is_active AS active,
                               CASE WHEN :channel = 'DINE_IN' THEN p.sell_dine_in ELSE p.sell_takeaway END AS sells_in_channel,
                               product_sale_window_open(p.available_from, p.available_to,
                                   (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::time) AS window_open
                        FROM product_variants v JOIN products p ON p.id = v.product_id
                        JOIN categories c ON c.id = p.category_id
                        WHERE v.id IN (:ids)""")
                .param("ids", variantIds).param("channel", channel.name())
                .query(row -> {
                    found.put(row.getLong("id"), new SaleVariant(row.getLong("product_id"),
                            row.getLong("category_id"), row.getString("name"), row.getLong("price"),
                            row.getBoolean("active"), row.getBoolean("sells_in_channel"), row.getBoolean("window_open")));
                });
        return found;
    }

    public Map<Long, List<MenuOptionGroupResponse>> optionGroups(Collection<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Map<Long, MenuOptionGroupResponse>> grouped = new HashMap<>();
        jdbc.sql("""
                        SELECT pg.product_id, g.id AS group_id, g.name AS group_name, g.kind,
                               g.min_select, g.max_select,
                               v.id AS value_id, v.name AS value_name, v.price, v.is_default,
                               v.is_available, v.display_order
                        FROM product_option_groups pg JOIN option_groups g ON g.id = pg.group_id
                        LEFT JOIN option_values v ON v.group_id = g.id
                        WHERE pg.product_id IN (:products)
                        ORDER BY pg.product_id, g.id, v.display_order, v.id""")
                .param("products", productIds)
                .query(row -> {
                    var productGroups = grouped.computeIfAbsent(row.getLong("product_id"), id -> new LinkedHashMap<>());
                    long groupId = row.getLong("group_id");
                    MenuOptionGroupResponse group = productGroups.get(groupId);
                    if (group == null) {
                        group = new MenuOptionGroupResponse();
                        group.setId(groupId);
                        group.setName(row.getString("group_name"));
                        group.setKind(OptionGroupKind.valueOf(row.getString("kind")));
                        group.setMinSelect(row.getInt("min_select"));
                        group.setMaxSelect(row.getInt("max_select"));
                        productGroups.put(groupId, group);
                    }
                    long valueId = row.getLong("value_id");
                    if (!row.wasNull()) {
                        var value = new OptionValueResponse();
                        value.setId(valueId);
                        value.setGroupId(groupId);
                        value.setName(row.getString("value_name"));
                        value.setPrice(row.getLong("price"));
                        value.setDefault(row.getBoolean("is_default"));
                        value.setAvailable(row.getBoolean("is_available"));
                        value.setDisplayOrder(row.getInt("display_order"));
                        group.getValues().add(value);
                    }
                });
        Map<Long, List<MenuOptionGroupResponse>> found = new HashMap<>();
        grouped.forEach((id, groups) -> found.put(id, new ArrayList<>(groups.values())));
        return found;
    }

    /** Cùng định lượng với deduct_order_item: scale nhỏ nhất, cộng công thức tùy chọn. */
    public List<String> productsOutOfStock(List<OrderItemRequest> lines, String channel) {
        Map<Long, BigDecimal> totals = new HashMap<>();
        Map<Long, BigDecimal> stock = new HashMap<>();
        Map<Long, Set<String>> names = new HashMap<>();
        for (OrderItemRequest line : lines) {
            List<Long> options = line.getOptionValueIds().isEmpty() ? List.of(-1L) : line.getOptionValueIds();
            jdbc.sql("""
                    SELECT q.ingredient_id, sum(q.qty) AS qty, g.on_hand, p.name, p.auto_sold_out
                    FROM (
                      SELECT r.ingredient_id, r.quantity * :quantity *
                        coalesce((SELECT min(s.percent) FROM option_scales s
                                  WHERE s.option_value_id IN (:options) AND s.ingredient_id = r.ingredient_id), 100) / 100 AS qty
                      FROM recipe_items r WHERE r.variant_id = :variant AND r.applies_to IN ('ALL', :channel)
                      UNION ALL
                      SELECT r.ingredient_id, r.quantity * :quantity
                      FROM option_recipe_items r WHERE r.option_value_id IN (:options)
                    ) q JOIN ingredients g ON g.id = q.ingredient_id
                    JOIN product_variants v ON v.id = :variant JOIN products p ON p.id = v.product_id
                    GROUP BY q.ingredient_id, g.on_hand, p.name, p.auto_sold_out
                    HAVING sum(q.qty) > 0
                    """).param("quantity", line.getQuantity()).param("options", options)
                    .param("variant", line.getVariantId()).param("channel", channel)
                    .query(row -> {
                        long id = row.getLong("ingredient_id");
                        totals.merge(id, row.getBigDecimal("qty"), BigDecimal::add);
                        stock.put(id, row.getBigDecimal("on_hand"));
                        if (row.getBoolean("auto_sold_out")) {
                            names.computeIfAbsent(id, ignored -> new java.util.TreeSet<>()).add(row.getString("name"));
                        }
                    });
        }
        return totals.entrySet().stream().filter(e -> e.getValue().compareTo(stock.get(e.getKey())) > 0)
                .flatMap(e -> names.getOrDefault(e.getKey(), Set.of()).stream()).distinct().sorted().toList();
    }

    @Getter
    @AllArgsConstructor
    public static final class SaleVariant {

        private final long productId;
        private final long categoryId;
        private final String name;
        private final long price;
        private final boolean active;
        private final boolean sellsInChannel;
        private final boolean windowOpen;
    }
}

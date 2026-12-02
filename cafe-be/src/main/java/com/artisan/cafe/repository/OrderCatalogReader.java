package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.OptionGroupKind;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.dto.response.MenuOptionGroupResponse;
import com.artisan.cafe.dto.response.OptionValueResponse;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    /** Tên món đang không đủ nguyên liệu ở kênh này theo v_variant_availability. */
    public List<String> productsOutOfStock(Collection<Long> variantIds, String channel) {
        return jdbc.sql("""
                        SELECT DISTINCT p.name FROM v_variant_availability a JOIN products p ON p.id = a.product_id
                        WHERE a.variant_id IN (:ids) AND a.channel = :channel AND NOT a.available
                        ORDER BY p.name""")
                .param("ids", variantIds).param("channel", channel).query(String.class).list();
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

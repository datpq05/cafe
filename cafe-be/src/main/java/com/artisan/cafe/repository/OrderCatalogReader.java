package com.artisan.cafe.repository;

import java.util.Collection;
import java.util.HashMap;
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

    public Map<Long, Long> productByVariant(Collection<Long> variantIds) {
        Map<Long, Long> found = new HashMap<>();
        jdbc.sql("SELECT id, product_id FROM product_variants WHERE id IN (:ids)").param("ids", variantIds)
                .query(row -> {
                    found.put(row.getLong("id"), row.getLong("product_id"));
                });
        return found;
    }

    public List<OptionGroupRule> groupsOfProduct(long productId) {
        return jdbc.sql("""
                        SELECT g.id, g.name, g.min_select, g.max_select
                        FROM product_option_groups pg JOIN option_groups g ON g.id = pg.group_id
                        WHERE pg.product_id = :product ORDER BY g.id""")
                .param("product", productId)
                .query((row, i) -> new OptionGroupRule(row.getLong(1), row.getString(2), row.getInt(3), row.getInt(4)))
                .list();
    }

    public Map<Long, Long> groupByValue(Collection<Long> valueIds) {
        Map<Long, Long> found = new HashMap<>();
        jdbc.sql("SELECT id, group_id FROM option_values WHERE id IN (:ids)").param("ids", valueIds)
                .query(row -> {
                    found.put(row.getLong("id"), row.getLong("group_id"));
                });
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
    public static final class OptionGroupRule {

        private final long id;
        private final String name;
        private final int minSelect;
        private final int maxSelect;
    }
}

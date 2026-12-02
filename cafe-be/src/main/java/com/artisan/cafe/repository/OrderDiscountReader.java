package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.PromotionKind;
import com.artisan.cafe.utils.DiscountCalculator.OrderLineInput;
import com.artisan.cafe.utils.DiscountCalculator.PromotionSpec;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class OrderDiscountReader {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public List<OrderLineInput> orderLines(long orderId) {
        Map<Long, List<Long>> toppingsByItem = new HashMap<>();
        jdbc.sql("""
                        SELECT oio.order_item_id, oio.price
                        FROM order_item_options oio
                        JOIN order_items oi ON oi.id = oio.order_item_id
                        JOIN option_values ov ON ov.id = oio.option_value_id
                        JOIN option_groups og ON og.id = ov.group_id
                        WHERE oi.order_id = :orderId
                          AND oi.kitchen_status <> 'CANCELLED'
                          AND og.kind = 'TOPPING'""")
                .param("orderId", orderId)
                .query((rs, i) -> {
                    toppingsByItem.computeIfAbsent(rs.getLong("order_item_id"), k -> new ArrayList<>())
                            .add(rs.getLong("price"));
                    return 1;
                }).list();

        return jdbc.sql("""
                        SELECT oi.id, oi.variant_id, p.id AS product_id, p.category_id,
                               oi.quantity, oi.base_price, oi.options_price
                        FROM order_items oi
                        JOIN product_variants pv ON pv.id = oi.variant_id
                        JOIN products p ON p.id = pv.product_id
                        WHERE oi.order_id = :orderId
                          AND oi.kitchen_status <> 'CANCELLED'
                        ORDER BY oi.id""")
                .param("orderId", orderId)
                .query((rs, i) -> new OrderLineInput(
                        rs.getLong("variant_id"),
                        rs.getLong("product_id"),
                        rs.getLong("category_id"),
                        rs.getInt("quantity"),
                        rs.getLong("base_price"),
                        rs.getLong("options_price"),
                        toppingsByItem.getOrDefault(rs.getLong("id"), List.of())))
                .list();
    }

    public List<PromoRow> allPromotions() {
        return jdbc.sql("""
                        SELECT id, code, name, kind, value, rule::text AS rule_json, max_discount, min_order,
                               min_tier_id, for_dine_in, for_takeaway, stackable,
                               starts_at, ends_at, weekdays, time_from::text AS time_from, time_to::text AS time_to,
                               usage_limit, per_customer_limit, used_count, is_active
                        FROM promotions
                        ORDER BY id""")
                .query((rs, i) -> {
                    long id = rs.getLong("id");
                    String rawRule = rs.getString("rule_json");
                    Map<String, Object> rule = rawRule == null || rawRule.isBlank()
                            ? Map.of()
                            : json.readValue(rawRule, new TypeReference<Map<String, Object>>() {});
                    java.sql.Array wkArr = rs.getArray("weekdays");
                    Set<Integer> weekdays = new HashSet<>();
                    if (wkArr != null) {
                        Object arr = wkArr.getArray();
                        if (arr instanceof Integer[] ints) {
                            for (Integer w : ints) {
                                if (w != null) {
                                    weekdays.add(w);
                                }
                            }
                        }
                    }
                    String tf = rs.getString("time_from");
                    String tt = rs.getString("time_to");
                    return new PromoRow(
                            id,
                            rs.getString("code"),
                            rs.getString("name"),
                            PromotionKind.valueOf(rs.getString("kind")),
                            rs.getObject("value", Long.class),
                            rule,
                            rs.getObject("max_discount", Long.class),
                            rs.getLong("min_order"),
                            rs.getObject("min_tier_id", Long.class),
                            rs.getBoolean("for_dine_in"),
                            rs.getBoolean("for_takeaway"),
                            rs.getBoolean("stackable"),
                            rs.getObject("starts_at", OffsetDateTime.class),
                            rs.getObject("ends_at", OffsetDateTime.class),
                            weekdays,
                            tf == null ? null : LocalTime.parse(tf),
                            tt == null ? null : LocalTime.parse(tt),
                            rs.getObject("usage_limit", Integer.class),
                            rs.getObject("per_customer_limit", Integer.class),
                            rs.getInt("used_count"),
                            rs.getBoolean("is_active"));
                }).list();
    }

    public Set<Long> promotionProductIds(long promoId) {
        return new HashSet<>(jdbc.sql("SELECT product_id FROM promotion_products WHERE promotion_id = :id")
                .param("id", promoId).query(Long.class).list());
    }

    public Set<Long> promotionCategoryIds(long promoId) {
        return new HashSet<>(jdbc.sql("SELECT category_id FROM promotion_categories WHERE promotion_id = :id")
                .param("id", promoId).query(Long.class).list());
    }

    public PromotionSpec toSpec(PromoRow row) {
        return new PromotionSpec(
                row.kind(),
                row.value(),
                row.rule(),
                row.maxDiscount(),
                row.minOrder(),
                promotionProductIds(row.id()),
                promotionCategoryIds(row.id()));
    }

    public int countCustomerPromoUsage(long promoId, long customerId) {
        return jdbc.sql("""
                        SELECT count(*) FROM order_discounts d
                        JOIN orders o ON o.id = d.order_id
                        WHERE d.promotion_id = :promoId
                          AND o.customer_id = :custId
                          AND o.status <> 'CANCELLED'""")
                .param("promoId", promoId)
                .param("custId", customerId)
                .query(Integer.class).single();
    }

    public long quotePromotionAmount(long promotionId, OrderChannel channel, Long customerId,
                                     long subtotal, long applicableSubtotal, long requested) {
        return jdbc.sql("""
                        SELECT quote_cart_promotion(p, :channel, :customerId, :subtotal, :applicable, :requested)
                        FROM promotions p WHERE id = :id""")
                .param("id", promotionId).param("channel", channel.name()).param("customerId", customerId)
                .param("subtotal", subtotal).param("applicable", applicableSubtotal)
                .param("requested", requested).query(Long.class).single();
    }

    public long vndPerPointRedeemed() {
        return jdbc.sql("SELECT setting_int('loyalty.vnd_per_point_redeemed')").query(Long.class).single();
    }

    public boolean hasNonStackablePromo(long orderId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM order_discounts d
                            JOIN promotions p ON p.id = d.promotion_id
                            WHERE d.order_id = :orderId AND NOT p.stackable
                        )""")
                .param("orderId", orderId).query(Boolean.class).single();
    }

    public boolean hasTierDiscount(long orderId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM order_discounts WHERE order_id = :orderId AND kind = 'TIER')")
                .param("orderId", orderId).query(Boolean.class).single();
    }

    public void deleteTierDiscount(long orderId) {
        jdbc.sql("DELETE FROM order_discounts WHERE order_id = :orderId AND kind = 'TIER'")
                .param("orderId", orderId).update();
    }

    public void insertTierDiscount(long orderId) {
        jdbc.sql("INSERT INTO order_discounts (order_id, kind) VALUES (:orderId, 'TIER')")
                .param("orderId", orderId).update();
    }

    public void insertPromotionDiscount(long orderId, long promotionId, long amount) {
        jdbc.sql("""
                        INSERT INTO order_discounts (order_id, kind, promotion_id, amount)
                        VALUES (:orderId, 'PROMOTION', :promoId, :amount)""")
                .param("orderId", orderId)
                .param("promoId", promotionId)
                .param("amount", amount)
                .update();
    }

    public int deletePromotionDiscounts(long orderId, Long promotionId) {
        if (promotionId != null) {
            return jdbc.sql("""
                            DELETE FROM order_discounts
                            WHERE order_id = :orderId AND kind = 'PROMOTION' AND promotion_id = :promoId""")
                    .param("orderId", orderId)
                    .param("promoId", promotionId)
                    .update();
        }
        return jdbc.sql("DELETE FROM order_discounts WHERE order_id = :orderId AND kind = 'PROMOTION'")
                .param("orderId", orderId).update();
    }

    public List<AppliedRulePromo> findAppliedRulePromotions(long orderId) {
        return jdbc.sql("""
                        SELECT d.promotion_id, p.name, p.kind
                        FROM order_discounts d
                        JOIN promotions p ON p.id = d.promotion_id
                        WHERE d.order_id = :orderId
                          AND d.kind = 'PROMOTION'
                          AND p.kind IN ('BUY_X_GET_Y', 'FREE_TOPPING', 'FREE_DRINK', 'COMBO')""")
                .param("orderId", orderId)
                .query((rs, i) -> new AppliedRulePromo(
                        rs.getLong("promotion_id"),
                        rs.getString("name"),
                        PromotionKind.valueOf(rs.getString("kind"))))
                .list();
    }

    public void redeemOrderPoints(long customerId, long orderId, long points) {
        jdbc.sql("""
                        INSERT INTO points_ledger (customer_id, order_id, kind, points, reason)
                        VALUES (:custId, :orderId, 'REDEEM_ORDER', :negPoints, 'Đổi điểm trên đơn')""")
                .param("custId", customerId)
                .param("orderId", orderId)
                .param("negPoints", -points)
                .update();
    }

    public Optional<VoucherRow> findVoucherByCode(UUID code) {
        return jdbc.sql("""
                        SELECT rr.id AS redemption_id, rr.customer_id, rr.expires_at, rr.used_at,
                               r.kind AS reward_kind, r.value AS reward_value
                        FROM reward_redemptions rr
                        JOIN rewards r ON r.id = rr.reward_id
                        WHERE rr.code = :code""")
                .param("code", code)
                .query((rs, i) -> new VoucherRow(
                        rs.getLong("redemption_id"),
                        rs.getLong("customer_id"),
                        rs.getObject("expires_at", OffsetDateTime.class),
                        rs.getObject("used_at", OffsetDateTime.class),
                        rs.getString("reward_kind"),
                        rs.getObject("reward_value", Long.class)))
                .optional();
    }

    public void insertRewardDiscount(long orderId, long redemptionId, long amount) {
        jdbc.sql("""
                        INSERT INTO order_discounts (order_id, kind, redemption_id, amount)
                        VALUES (:orderId, 'REWARD', :redemptionId, :amount)""")
                .param("orderId", orderId)
                .param("redemptionId", redemptionId)
                .param("amount", amount)
                .update();
    }

    public static final class AppliedRulePromo {
        private final long promotionId;
        private final String name;
        private final PromotionKind kind;

        public AppliedRulePromo(long promotionId, String name, PromotionKind kind) {
            this.promotionId = promotionId;
            this.name = name;
            this.kind = kind;
        }

        public long promotionId() {
            return promotionId;
        }

        public String name() {
            return name;
        }

        public PromotionKind kind() {
            return kind;
        }
    }

    public static final class VoucherRow {
        private final long redemptionId;
        private final long customerId;
        private final OffsetDateTime expiresAt;
        private final OffsetDateTime usedAt;
        private final String rewardKind;
        private final Long rewardValue;

        public VoucherRow(long redemptionId, long customerId, OffsetDateTime expiresAt, OffsetDateTime usedAt,
                          String rewardKind, Long rewardValue) {
            this.redemptionId = redemptionId;
            this.customerId = customerId;
            this.expiresAt = expiresAt;
            this.usedAt = usedAt;
            this.rewardKind = rewardKind;
            this.rewardValue = rewardValue;
        }

        public long redemptionId() {
            return redemptionId;
        }

        public long customerId() {
            return customerId;
        }

        public OffsetDateTime expiresAt() {
            return expiresAt;
        }

        public OffsetDateTime usedAt() {
            return usedAt;
        }

        public String rewardKind() {
            return rewardKind;
        }

        public Long rewardValue() {
            return rewardValue;
        }
    }

    public static final class PromoRow {
        private final long id;
        private final String code;
        private final String name;
        private final PromotionKind kind;
        private final Long value;
        private final Map<String, Object> rule;
        private final Long maxDiscount;
        private final long minOrder;
        private final Long minTierId;
        private final boolean forDineIn;
        private final boolean forTakeaway;
        private final boolean stackable;
        private final OffsetDateTime startsAt;
        private final OffsetDateTime endsAt;
        private final Set<Integer> weekdays;
        private final LocalTime timeFrom;
        private final LocalTime timeTo;
        private final Integer usageLimit;
        private final Integer perCustomerLimit;
        private final int usedCount;
        private final boolean active;

        public PromoRow(long id, String code, String name, PromotionKind kind, Long value, Map<String, Object> rule,
                        Long maxDiscount, long minOrder, Long minTierId, boolean forDineIn, boolean forTakeaway,
                        boolean stackable, OffsetDateTime startsAt, OffsetDateTime endsAt, Set<Integer> weekdays,
                        LocalTime timeFrom, LocalTime timeTo, Integer usageLimit, Integer perCustomerLimit,
                        int usedCount, boolean active) {
            this.id = id;
            this.code = code;
            this.name = name;
            this.kind = kind;
            this.value = value;
            this.rule = rule;
            this.maxDiscount = maxDiscount;
            this.minOrder = minOrder;
            this.minTierId = minTierId;
            this.forDineIn = forDineIn;
            this.forTakeaway = forTakeaway;
            this.stackable = stackable;
            this.startsAt = startsAt;
            this.endsAt = endsAt;
            this.weekdays = weekdays;
            this.timeFrom = timeFrom;
            this.timeTo = timeTo;
            this.usageLimit = usageLimit;
            this.perCustomerLimit = perCustomerLimit;
            this.usedCount = usedCount;
            this.active = active;
        }

        public long id() { return id; }
        public String code() { return code; }
        public String name() { return name; }
        public PromotionKind kind() { return kind; }
        public Long value() { return value; }
        public Map<String, Object> rule() { return rule; }
        public Long maxDiscount() { return maxDiscount; }
        public long minOrder() { return minOrder; }
        public Long minTierId() { return minTierId; }
        public boolean forDineIn() { return forDineIn; }
        public boolean forTakeaway() { return forTakeaway; }
        public boolean stackable() { return stackable; }
        public OffsetDateTime startsAt() { return startsAt; }
        public OffsetDateTime endsAt() { return endsAt; }
        public Set<Integer> weekdays() { return weekdays; }
        public LocalTime timeFrom() { return timeFrom; }
        public LocalTime timeTo() { return timeTo; }
        public Integer usageLimit() { return usageLimit; }
        public Integer perCustomerLimit() { return perCustomerLimit; }
        public int usedCount() { return usedCount; }
        public boolean active() { return active; }
    }
}

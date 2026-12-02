package com.artisan.cafe.utils;

import com.artisan.cafe.common.enums.PromotionKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tính số tiền giảm cho các loại khuyến mãi hoàn toàn thuần, không truy cập database, dùng số nguyên VND. */
public final class DiscountCalculator {

    private DiscountCalculator() {
    }

    public static long calculate(PromotionSpec promo, List<OrderLineInput> items) {
        if (promo == null || items == null || items.isEmpty()) {
            return 0L;
        }
        long subtotal = 0L;
        for (OrderLineInput item : items) {
            subtotal += item.lineTotal();
        }
        if (subtotal < promo.minOrder()) {
            return 0L;
        }

        List<OrderLineInput> applicable = items.stream()
                .filter(i -> promo.matches(i.productId(), i.categoryId()))
                .toList();
        if (applicable.isEmpty()) {
            return 0L;
        }
        long base = 0L;
        for (OrderLineInput item : applicable) {
            base += item.lineTotal();
        }
        if (base <= 0L) {
            return 0L;
        }

        long raw = switch (promo.kind()) {
            case PERCENT -> promo.value() == null ? 0L : percent(base, promo.value());
            case FIXED -> promo.value() == null ? 0L : promo.value();
            case BUY_X_GET_Y -> buyXGetY(promo, applicable);
            case FREE_TOPPING -> freeTopping(promo, applicable);
            case FREE_DRINK -> freeDrink(promo, applicable);
            case COMBO -> combo(promo, applicable);
        };

        long clamped = Math.min(Math.max(0L, raw), base);
        if (promo.maxDiscount() != null) {
            clamped = Math.min(clamped, promo.maxDiscount());
        }
        return Math.max(0L, clamped);
    }

    private static long buyXGetY(PromotionSpec promo, List<OrderLineInput> applicable) {
        int buy = intParam(promo.rule(), "buyQty", intParam(promo.rule(), "buy", 0));
        int get = intParam(promo.rule(), "getQty", intParam(promo.rule(), "get", 0));
        int discountPct = intParam(promo.rule(), "discountPercent", 100);
        if (buy <= 0 || get <= 0 || discountPct <= 0) {
            return 0L;
        }
        List<Long> unitPrices = new ArrayList<>();
        for (OrderLineInput item : applicable) {
            long unitPrice = item.unitTotal();
            for (int q = 0; q < item.quantity(); q++) {
                unitPrices.add(unitPrice);
            }
        }
        int groupSize = buy + get;
        int freeUnits = (unitPrices.size() / groupSize) * get;
        if (freeUnits <= 0) {
            return 0L;
        }
        unitPrices.sort(Comparator.naturalOrder());
        long sum = 0L;
        for (int i = 0; i < freeUnits; i++) {
            sum += percent(unitPrices.get(i), discountPct);
        }
        return sum;
    }

    private static long freeTopping(PromotionSpec promo, List<OrderLineInput> applicable) {
        int max = intParam(promo.rule(), "maxQty", intParam(promo.rule(), "max", 1));
        long maxPrice = longParam(promo.rule(), "maxPrice", Long.MAX_VALUE);
        if (max <= 0) {
            return 0L;
        }
        List<Long> toppingPrices = new ArrayList<>();
        for (OrderLineInput item : applicable) {
            for (long price : item.toppingUnitPrices()) {
                long capped = Math.min(price, maxPrice);
                for (int q = 0; q < item.quantity(); q++) {
                    toppingPrices.add(capped);
                }
            }
        }
        if (toppingPrices.isEmpty()) {
            return 0L;
        }
        toppingPrices.sort(Comparator.reverseOrder());
        long sum = 0L;
        int limit = Math.min(max, toppingPrices.size());
        for (int i = 0; i < limit; i++) {
            sum += toppingPrices.get(i);
        }
        return sum;
    }

    private static long freeDrink(PromotionSpec promo, List<OrderLineInput> applicable) {
        int max = intParam(promo.rule(), "maxQty", intParam(promo.rule(), "max", 1));
        long maxPrice = longParam(promo.rule(), "maxPrice", Long.MAX_VALUE);
        Set<Long> allowedVariants = new java.util.HashSet<>();
        if (promo.rule() != null && promo.rule().get("variantIds") instanceof List<?> ids) {
            for (Object id : ids) {
                if (id instanceof Number n) {
                    allowedVariants.add(n.longValue());
                }
            }
        }
        if (max <= 0) {
            return 0L;
        }
        List<Long> basePrices = new ArrayList<>();
        for (OrderLineInput item : applicable) {
            if (!allowedVariants.isEmpty() && !allowedVariants.contains(item.variantId())) {
                continue;
            }
            long capped = Math.min(item.basePrice(), maxPrice);
            for (int q = 0; q < item.quantity(); q++) {
                basePrices.add(capped);
            }
        }
        if (basePrices.isEmpty()) {
            return 0L;
        }
        basePrices.sort(Comparator.naturalOrder());
        long sum = 0L;
        int limit = Math.min(max, basePrices.size());
        for (int i = 0; i < limit; i++) {
            sum += basePrices.get(i);
        }
        return sum;
    }

    private static long combo(PromotionSpec promo, List<OrderLineInput> applicable) {
        long comboPrice = longParam(promo.rule(), "comboPrice", longParam(promo.rule(), "price", -1L));
        if (comboPrice < 0L || promo.rule() == null) {
            return 0L;
        }
        Object rawItems = promo.rule().get("items");
        if (rawItems instanceof List<?> ruleItems && !ruleItems.isEmpty()) {
            return comboByItems(comboPrice, ruleItems, applicable);
        }
        Object rawGroups = promo.rule().get("groups");
        if (rawGroups instanceof List<?> groups && !groups.isEmpty()) {
            return comboByVariantGroups(comboPrice, groups, applicable);
        }
        return 0L;
    }

    private static long comboByItems(long comboPrice, List<?> ruleItems, List<OrderLineInput> applicable) {
        // Mở rộng từng đơn vị còn trống từ đơn hàng (giá đơn vị giảm dần để trừ tiết kiệm nhất)
        List<UnitEntry> available = new ArrayList<>();
        for (OrderLineInput item : applicable) {
            for (int q = 0; q < item.quantity(); q++) {
                available.add(new UnitEntry(item.variantId(), item.productId(), item.categoryId(), item.unitTotal()));
            }
        }
        available.sort(Comparator.comparingLong(UnitEntry::unitTotal).reversed());

        long totalSavings = 0L;
        while (true) {
            List<Integer> pickedIndices = new ArrayList<>();
            boolean[] taken = new boolean[available.size()];
            long bundleSum = 0L;
            boolean ok = true;

            for (Object entryObj : ruleItems) {
                if (!(entryObj instanceof Map<?, ?> entry)) {
                    return 0L;
                }
                Long variantId = asLong(entry.get("variantId"));
                Long productId = asLong(entry.get("productId"));
                Long categoryId = asLong(entry.get("categoryId"));
                int qty = asLong(entry.get("quantity")) == null ? 0 : asLong(entry.get("quantity")).intValue();
                if (qty <= 0) {
                    return 0L;
                }
                int matched = 0;
                for (int i = 0; i < available.size() && matched < qty; i++) {
                    if (taken[i]) {
                        continue;
                    }
                    UnitEntry u = available.get(i);
                    boolean match = (variantId == null || u.variantId == variantId)
                            && (productId == null || u.productId == productId)
                            && (categoryId == null || u.categoryId == categoryId);
                    if (match) {
                        taken[i] = true;
                        pickedIndices.add(i);
                        bundleSum += u.unitTotal;
                        matched++;
                    }
                }
                if (matched < qty) {
                    ok = false;
                    break;
                }
            }
            if (!ok) {
                break;
            }
            pickedIndices.sort(Comparator.reverseOrder());
            for (int idx : pickedIndices) {
                available.remove(idx);
            }
            if (bundleSum > comboPrice) {
                totalSavings += bundleSum - comboPrice;
            }
        }
        return totalSavings;
    }

    private static long comboByVariantGroups(long comboPrice, List<?> groups, List<OrderLineInput> applicable) {
        Map<Long, List<Long>> unitsByVariant = new HashMap<>();
        for (OrderLineInput item : applicable) {
            List<Long> list = unitsByVariant.computeIfAbsent(item.variantId(), k -> new ArrayList<>());
            for (int q = 0; q < item.quantity(); q++) {
                list.add(item.unitTotal());
            }
        }
        unitsByVariant.values().forEach(l -> l.sort(Comparator.reverseOrder()));

        List<Set<Long>> groupSets = new ArrayList<>();
        for (Object g : groups) {
            if (!(g instanceof List<?> rawIds) || rawIds.isEmpty()) {
                return 0L;
            }
            Set<Long> set = new java.util.HashSet<>();
            for (Object id : rawIds) {
                if (id instanceof Number n) {
                    set.add(n.longValue());
                }
            }
            if (set.isEmpty()) {
                return 0L;
            }
            groupSets.add(set);
        }

        long totalSavings = 0L;
        while (true) {
            List<Long> chosenVariantPerGroup = new ArrayList<>();
            long bundleSum = 0L;
            boolean ok = true;
            Map<Long, Integer> usedIndexOffset = new HashMap<>();
            for (Set<Long> allowedVariants : groupSets) {
                Long bestVariant = null;
                long bestPrice = -1L;
                for (Long vid : allowedVariants) {
                    List<Long> list = unitsByVariant.get(vid);
                    int offset = usedIndexOffset.getOrDefault(vid, 0);
                    if (list != null && offset < list.size() && list.get(offset) > bestPrice) {
                        bestPrice = list.get(offset);
                        bestVariant = vid;
                    }
                }
                if (bestVariant == null) {
                    ok = false;
                    break;
                }
                usedIndexOffset.merge(bestVariant, 1, Integer::sum);
                chosenVariantPerGroup.add(bestVariant);
                bundleSum += bestPrice;
            }
            if (!ok) {
                break;
            }
            for (Long vid : chosenVariantPerGroup) {
                unitsByVariant.get(vid).remove(0);
            }
            if (bundleSum > comboPrice) {
                totalSavings += bundleSum - comboPrice;
            }
        }
        return totalSavings;
    }

    private static Long asLong(Object val) {
        return val instanceof Number n ? n.longValue() : null;
    }

    /** Phần trăm không âm làm tròn xuống đồng; nhân bằng BigInteger trước khi chia. */
    private static long percent(long amount, long pct) {
        return java.math.BigInteger.valueOf(amount).multiply(java.math.BigInteger.valueOf(pct))
                .divide(java.math.BigInteger.valueOf(100)).longValueExact();
    }

    private static final class UnitEntry {
        private final long variantId;
        private final long productId;
        private final long categoryId;
        private final long unitTotal;

        private UnitEntry(long variantId, long productId, long categoryId, long unitTotal) {
            this.variantId = variantId;
            this.productId = productId;
            this.categoryId = categoryId;
            this.unitTotal = unitTotal;
        }

        private long unitTotal() {
            return unitTotal;
        }
    }

    private static int intParam(Map<String, Object> rule, String key, int fallback) {
        if (rule == null) {
            return fallback;
        }
        Object v = rule.get(key);
        return v instanceof Number n ? n.intValue() : fallback;
    }

    private static long longParam(Map<String, Object> rule, String key, long fallback) {
        if (rule == null) {
            return fallback;
        }
        Object v = rule.get(key);
        return v instanceof Number n ? n.longValue() : fallback;
    }

    public static final class PromotionSpec {
        private final PromotionKind kind;
        private final Long value;
        private final Map<String, Object> rule;
        private final Long maxDiscount;
        private final long minOrder;
        private final Set<Long> productIds;
        private final Set<Long> categoryIds;

        public PromotionSpec(PromotionKind kind, Long value, Map<String, Object> rule, Long maxDiscount,
                             long minOrder, Set<Long> productIds, Set<Long> categoryIds) {
            this.kind = kind;
            this.value = value;
            this.rule = rule == null ? Map.of() : rule;
            this.maxDiscount = maxDiscount;
            this.minOrder = minOrder;
            this.productIds = productIds == null ? Set.of() : productIds;
            this.categoryIds = categoryIds == null ? Set.of() : categoryIds;
        }

        public boolean matches(long productId, long categoryId) {
            if (productIds.isEmpty() && categoryIds.isEmpty()) {
                return true;
            }
            return productIds.contains(productId) || categoryIds.contains(categoryId);
        }

        public PromotionKind kind() {
            return kind;
        }

        public Long value() {
            return value;
        }

        public Map<String, Object> rule() {
            return rule;
        }

        public Long maxDiscount() {
            return maxDiscount;
        }

        public long minOrder() {
            return minOrder;
        }
    }

    public static final class OrderLineInput {
        private final long variantId;
        private final long productId;
        private final long categoryId;
        private final int quantity;
        private final long basePrice;
        private final long optionsPrice;
        private final List<Long> toppingUnitPrices;

        public OrderLineInput(long variantId, long productId, long categoryId, int quantity,
                              long basePrice, long optionsPrice, List<Long> toppingUnitPrices) {
            this.variantId = variantId;
            this.productId = productId;
            this.categoryId = categoryId;
            this.quantity = quantity;
            this.basePrice = basePrice;
            this.optionsPrice = optionsPrice;
            this.toppingUnitPrices = toppingUnitPrices == null ? List.of() : toppingUnitPrices;
        }

        public long variantId() {
            return variantId;
        }

        public long productId() {
            return productId;
        }

        public long categoryId() {
            return categoryId;
        }

        public int quantity() {
            return quantity;
        }

        public long basePrice() {
            return basePrice;
        }

        public long unitTotal() {
            return Math.addExact(basePrice, optionsPrice);
        }

        public long lineTotal() {
            return Math.multiplyExact(quantity, unitTotal());
        }

        public List<Long> toppingUnitPrices() {
            return toppingUnitPrices;
        }
    }
}

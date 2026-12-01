package com.artisan.cafe.utils;

import com.artisan.cafe.common.enums.PromotionKind;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Kiểm tra thuần cấu trúc tham số khuyến mãi theo từng loại; dùng chung cho 006 và 005. */
public final class PromotionRuleValidator {

    private PromotionRuleValidator() {
    }

    public static Map<String, String> validate(PromotionKind kind, Long value, Map<String, Object> rule,
                                               OffsetDateTime startsAt, OffsetDateTime endsAt,
                                               LocalTime timeFrom, LocalTime timeTo,
                                               Collection<Integer> weekdays) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (startsAt != null && endsAt != null && !endsAt.isAfter(startsAt)) {
            fields.put("endsAt", "Thời điểm kết thúc phải sau thời điểm bắt đầu");
        }
        if ((timeFrom == null) != (timeTo == null)) {
            fields.put(timeFrom == null ? "timeFrom" : "timeTo", "Phải nhập cả giờ bắt đầu và kết thúc");
        } else if (timeFrom != null && !timeTo.isAfter(timeFrom)) {
            fields.put("timeTo", "Giờ kết thúc phải sau giờ bắt đầu (chưa hỗ trợ qua nửa đêm)");
        }
        if (weekdays != null) {
            for (Integer d : weekdays) {
                if (d == null || d < 1 || d > 7) {
                    fields.put("weekdays", "Ngày trong tuần phải từ 1 (Thứ Hai) đến 7 (Chủ Nhật)");
                    break;
                }
            }
        }
        if (kind == null) {
            fields.put("kind", "Cần chọn loại khuyến mãi");
            return fields;
        }
        Map<String, Object> safeRule = rule == null ? Map.of() : rule;
        switch (kind) {
            case PERCENT -> {
                if (value == null || value < 1 || value > 100) {
                    fields.put("value", "Phần trăm giảm phải từ 1 đến 100");
                }
            }
            case FIXED -> {
                if (value == null || value <= 0) {
                    fields.put("value", "Số tiền giảm phải lớn hơn 0");
                }
            }
            case BUY_X_GET_Y -> {
                requirePositiveInt(safeRule, "buyQty", "Cần nhập số lượng mua (buyQty >= 1)", fields);
                requirePositiveInt(safeRule, "getQty", "Cần nhập số lượng tặng (getQty >= 1)", fields);
                if (safeRule.containsKey("discountPercent")) {
                    Long pct = asLong(safeRule.get("discountPercent"));
                    if (pct == null || pct < 1 || pct > 100) {
                        fields.put("rule.discountPercent", "Phần trăm giảm món tặng phải từ 1 đến 100");
                    }
                }
            }
            case FREE_TOPPING -> {
                requirePositiveInt(safeRule, "maxQty", "Cần nhập số topping tối đa (maxQty >= 1)", fields);
                if (safeRule.containsKey("maxPrice")) {
                    Long maxPrice = asLong(safeRule.get("maxPrice"));
                    if (maxPrice == null || maxPrice < 0) {
                        fields.put("rule.maxPrice", "Giá tối đa không hợp lệ");
                    }
                }
            }
            case FREE_DRINK -> {
                boolean hasMaxPrice = safeRule.containsKey("maxPrice");
                boolean hasVariantIds = safeRule.get("variantIds") instanceof List<?> list && !list.isEmpty();
                if (!hasMaxPrice && !hasVariantIds) {
                    fields.put("rule.maxPrice", "Cần khai báo giá món tối đa (maxPrice) hoặc danh sách variantIds");
                } else if (hasMaxPrice) {
                    Long maxPrice = asLong(safeRule.get("maxPrice"));
                    if (maxPrice == null || maxPrice <= 0) {
                        fields.put("rule.maxPrice", "Giá món tối đa (maxPrice) phải lớn hơn 0");
                    }
                }
            }
            case COMBO -> {
                Object itemsObj = safeRule.get("items");
                if (!(itemsObj instanceof List<?> items) || items.isEmpty()) {
                    fields.put("rule.items", "Combo phải có danh sách món (items)");
                } else {
                    for (int i = 0; i < items.size(); i++) {
                        if (!(items.get(i) instanceof Map<?, ?> item)) {
                            fields.put("rule.items", "Phần tử combo không hợp lệ");
                            break;
                        }
                        boolean hasTarget = item.get("variantId") != null || item.get("productId") != null
                                || item.get("categoryId") != null;
                        Long qty = asLong(item.get("quantity"));
                        if (!hasTarget || qty == null || qty < 1) {
                            fields.put("rule.items", "Mỗi món combo cần variantId/productId/categoryId và quantity >= 1");
                            break;
                        }
                    }
                }
                Long comboPrice = asLong(safeRule.get("comboPrice"));
                if (comboPrice == null || comboPrice < 0) {
                    fields.put("rule.comboPrice", "Cần nhập giá combo (comboPrice >= 0)");
                }
            }
        }
        return fields;
    }

    private static void requirePositiveInt(Map<String, Object> rule, String key, String message,
                                           Map<String, String> fields) {
        Long val = asLong(rule.get(key));
        if (val == null || val < 1) {
            fields.put("rule." + key, message);
        }
    }

    private static Long asLong(Object raw) {
        if (raw instanceof Integer i) {
            return i.longValue();
        }
        if (raw instanceof Long l) {
            return l;
        }
        if (raw instanceof BigInteger bi) {
            try {
                return bi.longValueExact();
            } catch (ArithmeticException e) {
                return null;
            }
        }
        if (raw instanceof BigDecimal bd && bd.stripTrailingZeros().scale() <= 0) {
            try {
                return bd.longValueExact();
            } catch (ArithmeticException e) {
                return null;
            }
        }
        return null;
    }
}

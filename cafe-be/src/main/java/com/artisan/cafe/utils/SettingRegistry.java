package com.artisan.cafe.utils;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.exception.AppException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import tools.jackson.databind.json.JsonMapper;

/** Khai báo tập trung kiểu và khoảng hợp lệ cho toàn bộ khóa cài đặt hệ thống (FR-002). */
public final class SettingRegistry {

    private static final Pattern HH_MM = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");

    private static final Map<String, SettingSpec> SPECS = Map.ofEntries(
            Map.entry("store.name", SettingSpec.text(120)),
            Map.entry("store.open_time", SettingSpec.time()),
            Map.entry("store.close_time", SettingSpec.time()),
            Map.entry("order.prep_minutes", SettingSpec.integer(1, 180)),
            Map.entry("order.allow_dine_in", SettingSpec.bool()),
            Map.entry("order.allow_takeaway", SettingSpec.bool()),
            Map.entry("order.takeaway_prepaid", SettingSpec.bool()),
            Map.entry("order.web_expire_minutes", SettingSpec.integer(5, 240)),
            Map.entry("payment.vnpay_expire_minutes", SettingSpec.integer(5, 120)),
            Map.entry("loyalty.vnd_per_point", SettingSpec.integer(100, 1_000_000)),
            Map.entry("loyalty.vnd_per_point_redeemed", SettingSpec.integer(1, 100_000)),
            Map.entry("cash.reason_threshold", SettingSpec.integer(0, 10_000_000)),
            Map.entry("tax.rate_percent", SettingSpec.nullableInteger(0, 100)),
            Map.entry("payroll.insurance_employee_percent", SettingSpec.nullableInteger(0, 100)),
            Map.entry("payroll.insurance_employer_percent", SettingSpec.nullableInteger(0, 100)),
            Map.entry("payroll.overtime_percent", SettingSpec.integer(100, 500)),
            Map.entry("payroll.advance_request_max_vnd", SettingSpec.integer(0, Long.MAX_VALUE)),
            Map.entry("printer.receipt_name", SettingSpec.nullableText(120)),
            Map.entry("printer.kitchen_name", SettingSpec.nullableText(120)),
            Map.entry("printer.paper_width_mm", SettingSpec.integer(58, 80)),
            Map.entry("printer.auto_print_on_payment", SettingSpec.bool()),
            Map.entry("inventory.stocktake_loss_limit_percent", SettingSpec.integer(0, 100)),
            Map.entry("attendance.grace_minutes", SettingSpec.integer(0, 60)),
            Map.entry("attendance.early_minutes", SettingSpec.integer(0, 240)),
            Map.entry("attendance.allowed_ips", SettingSpec.stringList())
    );

    private SettingRegistry() {
    }

    public static SettingSpec specOf(String key) {
        SettingSpec spec = key == null ? null : SPECS.get(key);
        if (spec == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Khóa cài đặt không hợp lệ: " + key);
        }
        return spec;
    }

    public static String validateAndSerialize(String key, Object rawValue, JsonMapper mapper) {
        SettingSpec spec = specOf(key);
        Object normalized = spec.validate(key, rawValue);
        return mapper.writeValueAsString(normalized);
    }

    public enum ValueType {
        TEXT, TIME, INTEGER, BOOLEAN, STRING_LIST
    }

    public static final class SettingSpec {
        private final ValueType type;
        private final Long min;
        private final Long max;
        private final boolean nullable;

        private SettingSpec(ValueType type, Long min, Long max, boolean nullable) {
            this.type = type;
            this.min = min;
            this.max = max;
            this.nullable = nullable;
        }

        public ValueType getType() {
            return type;
        }

        public Long getMin() {
            return min;
        }

        public Long getMax() {
            return max;
        }

        static SettingSpec text(long maxLen) {
            return new SettingSpec(ValueType.TEXT, 1L, maxLen, false);
        }

        static SettingSpec nullableText(long maxLen) {
            return new SettingSpec(ValueType.TEXT, 1L, maxLen, true);
        }

        static SettingSpec time() {
            return new SettingSpec(ValueType.TIME, null, null, false);
        }

        static SettingSpec integer(long min, long max) {
            return new SettingSpec(ValueType.INTEGER, min, max, false);
        }

        static SettingSpec nullableInteger(long min, long max) {
            return new SettingSpec(ValueType.INTEGER, min, max, true);
        }

        static SettingSpec bool() {
            return new SettingSpec(ValueType.BOOLEAN, null, null, false);
        }

        static SettingSpec stringList() {
            return new SettingSpec(ValueType.STRING_LIST, null, 50L, false);
        }

        Object validate(String key, Object raw) {
            if (raw == null) {
                if (nullable) {
                    return null;
                }
                throw new AppException(ErrorCode.INVALID_INPUT, "Cài đặt " + key + " không được để trống");
            }
            return switch (type) {
                case TEXT -> {
                    if (!(raw instanceof String s) || s.isBlank() || s.trim().length() > max) {
                        throw new AppException(ErrorCode.INVALID_INPUT,
                                "Cài đặt " + key + " phải là chuỗi tối đa " + max + " ký tự");
                    }
                    yield s.trim();
                }
                case TIME -> {
                    if (!(raw instanceof String s) || !HH_MM.matcher(s.trim()).matches()) {
                        throw new AppException(ErrorCode.INVALID_INPUT,
                                "Cài đặt " + key + " phải đúng định dạng HH:mm");
                    }
                    LocalTime.parse(s.trim());
                    yield s.trim();
                }
                case INTEGER -> {
                    if (!(raw instanceof Integer || raw instanceof Long)) {
                        throw new AppException(ErrorCode.INVALID_INPUT,
                                "Cài đặt " + key + " phải là số nguyên");
                    }
                    long num = ((Number) raw).longValue();
                    if ("printer.paper_width_mm".equals(key) && num != 58 && num != 80) {
                        throw new AppException(ErrorCode.INVALID_INPUT, "Khổ giấy phải là 58 hoặc 80 mm");
                    }
                    if (num < min || num > max) {
                        throw new AppException(ErrorCode.INVALID_INPUT,
                                "Cài đặt " + key + " phải nằm trong [" + min + ", " + max + "]");
                    }
                    yield num;
                }
                case BOOLEAN -> {
                    if (!(raw instanceof Boolean b)) {
                        throw new AppException(ErrorCode.INVALID_INPUT,
                                "Cài đặt " + key + " phải là true hoặc false");
                    }
                    yield b;
                }
                case STRING_LIST -> {
                    if (!(raw instanceof List<?> list) || list.size() > max) {
                        throw new AppException(ErrorCode.INVALID_INPUT,
                                "Cài đặt " + key + " phải là danh sách chuỗi");
                    }
                    List<String> out = new ArrayList<>();
                    for (Object elem : list) {
                        if (!(elem instanceof String s) || s.isBlank()) {
                            throw new AppException(ErrorCode.INVALID_INPUT,
                                    "Mục trong " + key + " phải là chuỗi không rỗng");
                        }
                        out.add(s.trim());
                    }
                    yield out;
                }
            };
        }
    }
}

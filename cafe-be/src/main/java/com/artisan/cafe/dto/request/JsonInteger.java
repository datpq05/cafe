package com.artisan.cafe.dto.request;

import tools.jackson.databind.JsonNode;

/** Tiền VND và điểm nhận số nguyên JSON trong miền long, không làm tròn hoặc cắt phần lẻ. */
final class JsonInteger {
    private JsonInteger() {
    }

    static Long nullable(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isIntegralNumber() || !value.canConvertToLong()) {
            throw new IllegalArgumentException("Giá trị phải là số nguyên");
        }
        return value.asLong();
    }
}

package com.artisan.cafe.utils;

import java.util.ArrayList;
import java.util.List;

/** Chia đều số tiền nguyên VND; phần dư cộng vào phần đầu tiên. */
public final class MoneySplit {

    private MoneySplit() {
    }

    public static List<Long> splitEqual(long totalVnd, int parts) {
        if (totalVnd < 0) {
            throw new IllegalArgumentException("Tổng tiền không được âm");
        }
        if (parts <= 0) {
            throw new IllegalArgumentException("Số phần chia phải lớn hơn 0");
        }
        long base = totalVnd / parts;
        long remainder = totalVnd % parts;
        List<Long> result = new ArrayList<>(parts);
        for (int i = 0; i < parts; i++) {
            result.add(i == 0 ? base + remainder : base);
        }
        return result;
    }
}

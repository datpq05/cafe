package com.artisan.cafe.utils;

import java.time.Duration;
import java.time.OffsetDateTime;

/** Tính phút thiếu theo quyết định D18: vượt ngưỡng bỏ qua thì tính toàn bộ phút trễ cộng phút về sớm, không bù. */
public final class AttendanceCalculator {

    private AttendanceCalculator() {
    }

    public static int missingMinutes(OffsetDateTime shiftStart, OffsetDateTime shiftEnd,
                                     OffsetDateTime checkIn, OffsetDateTime checkOut,
                                     int graceMinutes) {
        if (shiftStart == null || shiftEnd == null || checkIn == null || checkOut == null) {
            return 0;
        }
        long shiftDuration = Math.max(0, Duration.between(shiftStart, shiftEnd).toMinutes());
        long lateRaw = Duration.between(shiftStart, checkIn).toMinutes();
        long lateMissing = lateRaw > Math.max(0, graceMinutes) ? lateRaw : 0;

        long earlyRaw = Duration.between(checkOut, shiftEnd).toMinutes();
        long earlyMissing = Math.max(0, earlyRaw);

        return Math.toIntExact(Math.min(shiftDuration, lateMissing + earlyMissing));
    }
}

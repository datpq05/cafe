package com.artisan.cafe;

import com.artisan.cafe.utils.AttendanceCalculator;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AttendanceCalculatorTests {

    private static final OffsetDateTime SHIFT_START = OffsetDateTime.parse("2026-12-10T06:30:00+07:00");
    private static final OffsetDateTime SHIFT_END = OffsetDateTime.parse("2026-12-10T14:30:00+07:00");

    @Test
    void treVuotNguongTinhToanBoPhutTreTrongNguongBangKhong() {
        // Spec US3 #7: vào 06:42 cho ca 06:30, cho phép 5 phút -> thiếu 12 phút
        assertThat(AttendanceCalculator.missingMinutes(
                SHIFT_START, SHIFT_END,
                OffsetDateTime.parse("2026-12-10T06:42:00+07:00"),
                SHIFT_END, 5)).isEqualTo(12);

        // Vào 06:34 -> thiếu 0
        assertThat(AttendanceCalculator.missingMinutes(
                SHIFT_START, SHIFT_END,
                OffsetDateTime.parse("2026-12-10T06:34:00+07:00"),
                SHIFT_END, 5)).isZero();

        // Đúng ranh giới 06:35 -> không vượt ngưỡng -> thiếu 0
        assertThat(AttendanceCalculator.missingMinutes(
                SHIFT_START, SHIFT_END,
                OffsetDateTime.parse("2026-12-10T06:35:00+07:00"),
                SHIFT_END, 5)).isZero();
    }

    @Test
    void phanLamNgoaiCaKhongBuPhutThieuVaHoTroCaQuaNuaDem() {
        // Vào trễ 12 phút và về trễ 30 phút -> vẫn thiếu 12 phút
        assertThat(AttendanceCalculator.missingMinutes(
                SHIFT_START, SHIFT_END,
                OffsetDateTime.parse("2026-12-10T06:42:00+07:00"),
                OffsetDateTime.parse("2026-12-10T15:00:00+07:00"), 5)).isEqualTo(12);

        // Vào sớm 15 phút và về sớm 10 phút -> thiếu 10 phút
        assertThat(AttendanceCalculator.missingMinutes(
                SHIFT_START, SHIFT_END,
                OffsetDateTime.parse("2026-12-10T06:15:00+07:00"),
                OffsetDateTime.parse("2026-12-10T14:20:00+07:00"), 5)).isEqualTo(10);

        // Ca qua nửa đêm 22:30 -> 02:00 hôm sau
        OffsetDateTime nightStart = OffsetDateTime.parse("2026-12-10T22:30:00+07:00");
        OffsetDateTime nightEnd = OffsetDateTime.parse("2026-12-11T02:00:00+07:00");
        assertThat(AttendanceCalculator.missingMinutes(
                nightStart, nightEnd,
                OffsetDateTime.parse("2026-12-10T22:40:00+07:00"),
                OffsetDateTime.parse("2026-12-11T01:50:00+07:00"), 5)).isEqualTo(20);

        // Ngoài ca -> 0
        assertThat(AttendanceCalculator.missingMinutes(
                null, null,
                OffsetDateTime.parse("2026-12-10T08:00:00+07:00"),
                OffsetDateTime.parse("2026-12-10T10:00:00+07:00"), 5)).isZero();
    }
}

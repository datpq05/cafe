package com.artisan.cafe;

import com.artisan.cafe.common.enums.PayType;
import com.artisan.cafe.utils.PayrollCalculator;
import com.artisan.cafe.utils.PayrollCalculator.CompSegment;
import com.artisan.cafe.utils.PayrollCalculator.EmployeePayrollInput;
import com.artisan.cafe.utils.PayrollCalculator.PayslipComputation;
import com.artisan.cafe.utils.PayrollCalculator.WorkEntry;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PayrollCalculatorTests {

    private static final LocalDate NOV_2026 = LocalDate.of(2026, 11, 1);
    private static final BigDecimal BH_EMP = new BigDecimal("10.5");
    private static final BigDecimal BH_ORG = new BigDecimal("21.5");

    @Test
    void tinhDungCacNhanVienMauCanvasVaDoiMucLuongGiuaThang() {
        // 1. Lê Quốc Huy: 10.400.000đ / 26 công, OT 8h, phụ cấp 500k, thiếu 1h, BH 10.5%, tạm ứng 2tr -> 8.358.000đ
        List<WorkEntry> huyEntries = new ArrayList<>();
        for (int i = 1; i <= 26; i++) {
            huyEntries.add(new WorkEntry(NOV_2026.plusDays(i - 1), 480, 480, i == 1 ? 480 : 0, i == 2 ? 60 : 0, false, false));
        }
        PayslipComputation huy = PayrollCalculator.calculate(new EmployeePayrollInput(
                NOV_2026, true,
                List.of(new CompSegment(LocalDate.of(2025, 3, 1), null, PayType.MONTHLY, 10_400_000L, 26, 500_000L)),
                huyEntries, 0L, 0L, 2_000_000L, 150, BH_EMP, BH_ORG));
        assertThat(huy.basePay()).isEqualTo(10_400_000L);
        assertThat(huy.overtimePay()).isEqualTo(600_000L);
        assertThat(huy.shortTime()).isEqualTo(50_000L);
        assertThat(huy.insurance()).isEqualTo(1_092_000L);
        assertThat(huy.netPay()).isEqualTo(8_358_000L);

        // 2. Phạm Thu Hà: 8.320.000đ / 25/26 công, OT 4h, phụ cấp 500k, thiếu 2.5h, BH 10.5% -> 7.766.400đ
        List<WorkEntry> haEntries = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            haEntries.add(new WorkEntry(NOV_2026.plusDays(i - 1), 480, 480, i == 1 ? 240 : 0, i == 2 ? 150 : 0, false, false));
        }
        PayslipComputation ha = PayrollCalculator.calculate(new EmployeePayrollInput(
                NOV_2026, true,
                List.of(new CompSegment(LocalDate.of(2025, 3, 15), null, PayType.MONTHLY, 8_320_000L, 26, 500_000L)),
                haEntries, 0L, 0L, 0L, 150, BH_EMP, BH_ORG));
        assertThat(ha.basePay()).isEqualTo(8_000_000L);
        assertThat(ha.netPay()).isEqualTo(7_766_400L);

        // 3. Võ Gia Khánh: 26.000đ/giờ, 104h, phụ cấp 200k, thiếu 2h -> 2.852.000đ
        List<WorkEntry> khanhEntries = new ArrayList<>();
        for (int i = 1; i <= 13; i++) {
            khanhEntries.add(new WorkEntry(NOV_2026.plusDays(i - 1), 480, 480, 0, i == 1 ? 120 : 0, false, false));
        }
        PayslipComputation khanh = PayrollCalculator.calculate(new EmployeePayrollInput(
                NOV_2026, false,
                List.of(new CompSegment(LocalDate.of(2025, 6, 1), null, PayType.HOURLY, 26_000L, null, 200_000L)),
                khanhEntries, 0L, 0L, 0L, 150, BH_EMP, BH_ORG));
        assertThat(khanh.basePay()).isEqualTo(2_704_000L);
        assertThat(khanh.netPay()).isEqualTo(2_852_000L);

        // 4. Đổi mức lương giữa tháng (1..15 giá 26k, 16..30 giá 30k)
        PayslipComputation split = PayrollCalculator.calculate(new EmployeePayrollInput(
                NOV_2026, false,
                List.of(
                        new CompSegment(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 15), PayType.HOURLY, 26_000L, null, 200_000L),
                        new CompSegment(LocalDate.of(2026, 11, 16), null, PayType.HOURLY, 30_000L, null, 400_000L)
                ),
                List.of(
                        new WorkEntry(LocalDate.of(2026, 11, 10), 480, 480, 0, 0, false, false),
                        new WorkEntry(LocalDate.of(2026, 11, 20), 480, 480, 0, 0, false, false)
                ),
                0L, 0L, 0L, 150, BH_EMP, BH_ORG));
        // 8h * 26k + 8h * 30k = 208k + 240k = 448k; phụ cấp = 200k*15/30 + 400k*15/30 = 300k
        assertThat(split.basePay()).isEqualTo(448_000L);
        assertThat(split.allowance()).isEqualTo(300_000L);

        // 5. Khấu trừ lớn hơn thu nhập -> đánh dấu negativeNet
        PayslipComputation negative = PayrollCalculator.calculate(new EmployeePayrollInput(
                NOV_2026, false,
                List.of(new CompSegment(LocalDate.of(2026, 1, 1), null, PayType.HOURLY, 25_000L, null, 0L)),
                List.of(new WorkEntry(LocalDate.of(2026, 11, 5), 240, 240, 0, 0, false, false)),
                0L, 0L, 500_000L, 150, BH_EMP, BH_ORG));
        assertThat(negative.negativeNet()).isTrue();
    }
}

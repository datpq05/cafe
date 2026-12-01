package com.artisan.cafe.utils;

import com.artisan.cafe.common.enums.PayType;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Tính lương thuần bằng BigDecimal (HALF_UP về VND ở từng khoản), không truy cập database. */
public final class PayrollCalculator {

    private static final BigDecimal SIXTY = BigDecimal.valueOf(60);
    private static final BigDecimal EIGHT = BigDecimal.valueOf(8);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final MathContext MC = new MathContext(16, RoundingMode.HALF_UP);

    private PayrollCalculator() {
    }

    public static PayslipComputation calculate(EmployeePayrollInput input) {
        YearMonth month = YearMonth.from(input.periodMonth());
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.atEndOfMonth();
        long daysInMonth = month.lengthOfMonth();

        List<CompSegment> comps = input.compensations().stream()
                .sorted(Comparator.comparing(CompSegment::validFrom))
                .toList();

        BigDecimal basePay = BigDecimal.ZERO;
        BigDecimal overtimePay = BigDecimal.ZERO;
        BigDecimal shortTime = BigDecimal.ZERO;
        BigDecimal workedDays = BigDecimal.ZERO;
        BigDecimal workedMinutesTotal = BigDecimal.ZERO;

        Set<LocalDate> uniqueMonthlyDays = new LinkedHashSet<>();
        List<WorkEntry> orderedEntries = input.entries().stream()
                .sorted(Comparator.comparing(WorkEntry::workDate))
                .toList();

        BigDecimal otRate = BigDecimal.valueOf(input.overtimePercent()).divide(HUNDRED, MC);

        for (WorkEntry entry : orderedEntries) {
            CompSegment comp = findComp(comps, entry.workDate());
            if (comp == null) {
                continue;
            }
            if (comp.payType() == PayType.MONTHLY) {
                int stdDays = comp.standardDays() != null ? comp.standardDays() : 26;
                BigDecimal hourlyRate = BigDecimal.valueOf(comp.amount())
                        .divide(BigDecimal.valueOf(stdDays), MC)
                        .divide(EIGHT, MC);

                // Mỗi ngày có chấm công trong ca hoặc nghỉ phép hưởng lương chỉ tính tối đa 1 ngày công, tổng tối đa standard_days
                if ((!entry.outsideShift() || entry.paidLeave())
                        && uniqueMonthlyDays.add(entry.workDate()) && uniqueMonthlyDays.size() <= stdDays) {
                    BigDecimal dayPay = BigDecimal.valueOf(comp.amount())
                            .divide(BigDecimal.valueOf(stdDays), MC);
                    basePay = basePay.add(dayPay);
                    workedDays = workedDays.add(BigDecimal.ONE);
                }
                if (entry.overtimeMinutes() > 0) {
                    BigDecimal ot = hourlyRate
                            .multiply(BigDecimal.valueOf(entry.overtimeMinutes()))
                            .divide(SIXTY, MC)
                            .multiply(otRate);
                    overtimePay = overtimePay.add(ot);
                }
                if (entry.missingMinutes() > 0) {
                    BigDecimal st = hourlyRate
                            .multiply(BigDecimal.valueOf(entry.missingMinutes()))
                            .divide(SIXTY, MC);
                    shortTime = shortTime.add(st);
                }
                workedMinutesTotal = workedMinutesTotal.add(BigDecimal.valueOf(entry.workedMinutes()));
            } else if (comp.payType() == PayType.HOURLY) {
                BigDecimal hourlyRate = BigDecimal.valueOf(comp.amount());
                if (!entry.paidLeave() && entry.shiftMinutes() > 0 && !entry.outsideShift()) {
                    BigDecimal shiftPay = hourlyRate
                            .multiply(BigDecimal.valueOf(entry.shiftMinutes()))
                            .divide(SIXTY, MC);
                    basePay = basePay.add(shiftPay);
                    if (uniqueMonthlyDays.add(entry.workDate())) {
                        workedDays = workedDays.add(BigDecimal.ONE);
                    }
                    workedMinutesTotal = workedMinutesTotal.add(BigDecimal.valueOf(entry.shiftMinutes()));
                }
                if (entry.overtimeMinutes() > 0) {
                    BigDecimal ot = hourlyRate
                            .multiply(BigDecimal.valueOf(entry.overtimeMinutes()))
                            .divide(SIXTY, MC)
                            .multiply(otRate);
                    overtimePay = overtimePay.add(ot);
                }
                if (entry.missingMinutes() > 0) {
                    BigDecimal st = hourlyRate
                            .multiply(BigDecimal.valueOf(entry.missingMinutes()))
                            .divide(SIXTY, MC);
                    shortTime = shortTime.add(st);
                }
            } else { // PER_SHIFT
                if (!entry.paidLeave() && entry.shiftMinutes() > 0 && !entry.outsideShift()) {
                    basePay = basePay.add(BigDecimal.valueOf(comp.amount()));
                    if (uniqueMonthlyDays.add(entry.workDate())) {
                        workedDays = workedDays.add(BigDecimal.ONE);
                    }
                    workedMinutesTotal = workedMinutesTotal.add(BigDecimal.valueOf(entry.shiftMinutes()));
                }
                BigDecimal hourlyRate = entry.shiftMinutes() > 0
                        ? BigDecimal.valueOf(comp.amount()).multiply(SIXTY).divide(BigDecimal.valueOf(entry.shiftMinutes()), MC)
                        : BigDecimal.ZERO;
                if (entry.overtimeMinutes() > 0) {
                    BigDecimal ot = hourlyRate
                            .multiply(BigDecimal.valueOf(entry.overtimeMinutes()))
                            .divide(SIXTY, MC)
                            .multiply(otRate);
                    overtimePay = overtimePay.add(ot);
                }
                if (entry.missingMinutes() > 0) {
                    BigDecimal st = hourlyRate
                            .multiply(BigDecimal.valueOf(entry.missingMinutes()))
                            .divide(SIXTY, MC);
                    shortTime = shortTime.add(st);
                }
            }
        }

        // Phụ cấp: chia theo ngày khi đổi mức giữa tháng (1 mức phủ cả kỳ thì giữ nguyên 100%)
        BigDecimal allowanceDecimal = BigDecimal.ZERO;
        if (comps.size() == 1) {
            allowanceDecimal = BigDecimal.valueOf(comps.get(0).allowance());
        } else {
            for (CompSegment seg : comps) {
                LocalDate from = seg.validFrom().isAfter(monthStart) ? seg.validFrom() : monthStart;
                LocalDate to = seg.validTo() != null && seg.validTo().isBefore(monthEnd) ? seg.validTo() : monthEnd;
                if (!to.isBefore(from)) {
                    long activeDays = java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1;
                    BigDecimal segAllowance = BigDecimal.valueOf(seg.allowance())
                            .multiply(BigDecimal.valueOf(activeDays))
                            .divide(BigDecimal.valueOf(daysInMonth), MC);
                    allowanceDecimal = allowanceDecimal.add(segAllowance);
                }
            }
        }

        long basePayVnd = roundVnd(basePay);
        long overtimePayVnd = roundVnd(overtimePay);
        long allowanceVnd = roundVnd(allowanceDecimal);
        long shortTimeVnd = roundVnd(shortTime);

        long insuranceVnd = 0L;
        long employerInsuranceVnd = 0L;
        if (input.hasInsurance() && !comps.isEmpty()) {
            CompSegment latest = comps.get(comps.size() - 1);
            BigDecimal baseForIns = BigDecimal.valueOf(latest.amount());
            if (input.insuranceEmployeePercent() != null) {
                insuranceVnd = roundVnd(baseForIns.multiply(input.insuranceEmployeePercent()).divide(HUNDRED, MC));
            }
            if (input.insuranceEmployerPercent() != null) {
                employerInsuranceVnd = roundVnd(baseForIns.multiply(input.insuranceEmployerPercent()).divide(HUNDRED, MC));
            }
        }

        BigDecimal workedHours = workedMinutesTotal.divide(SIXTY, 2, RoundingMode.HALF_UP);
        long grossPay = basePayVnd + overtimePayVnd + allowanceVnd + input.bonus();
        long deductions = shortTimeVnd + insuranceVnd + input.incomeTax() + input.advance();
        long rawNet = grossPay - deductions;

        return new PayslipComputation(
                workedDays.setScale(2, RoundingMode.HALF_UP),
                workedHours,
                basePayVnd,
                overtimePayVnd,
                allowanceVnd,
                input.bonus(),
                shortTimeVnd,
                insuranceVnd,
                input.incomeTax(),
                input.advance(),
                employerInsuranceVnd,
                grossPay,
                rawNet);
    }

    private static CompSegment findComp(List<CompSegment> comps, LocalDate date) {
        for (CompSegment c : comps) {
            if (!date.isBefore(c.validFrom()) && (c.validTo() == null || !date.isAfter(c.validTo()))) {
                return c;
            }
        }
        return null;
    }

    private static long roundVnd(BigDecimal value) {
        return value.setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    public static final class CompSegment {
        private final LocalDate validFrom;
        private final LocalDate validTo;
        private final PayType payType;
        private final long amount;
        private final Integer standardDays;
        private final long allowance;

        public CompSegment(LocalDate validFrom, LocalDate validTo, PayType payType,
                           long amount, Integer standardDays, long allowance) {
            this.validFrom = validFrom;
            this.validTo = validTo;
            this.payType = payType;
            this.amount = amount;
            this.standardDays = standardDays;
            this.allowance = allowance;
        }

        public LocalDate validFrom() { return validFrom; }
        public LocalDate validTo() { return validTo; }
        public PayType payType() { return payType; }
        public long amount() { return amount; }
        public Integer standardDays() { return standardDays; }
        public long allowance() { return allowance; }
    }

    public static final class WorkEntry {
        private final LocalDate workDate;
        private final int shiftMinutes;
        private final int workedMinutes;
        private final int overtimeMinutes;
        private final int missingMinutes;
        private final boolean outsideShift;
        private final boolean paidLeave;

        public WorkEntry(LocalDate workDate, int shiftMinutes, int workedMinutes, int overtimeMinutes,
                         int missingMinutes, boolean outsideShift, boolean paidLeave) {
            this.workDate = workDate;
            this.shiftMinutes = shiftMinutes;
            this.workedMinutes = workedMinutes;
            this.overtimeMinutes = overtimeMinutes;
            this.missingMinutes = missingMinutes;
            this.outsideShift = outsideShift;
            this.paidLeave = paidLeave;
        }

        public LocalDate workDate() { return workDate; }
        public int shiftMinutes() { return shiftMinutes; }
        public int workedMinutes() { return workedMinutes; }
        public int overtimeMinutes() { return overtimeMinutes; }
        public int missingMinutes() { return missingMinutes; }
        public boolean outsideShift() { return outsideShift; }
        public boolean paidLeave() { return paidLeave; }
    }

    public static final class EmployeePayrollInput {
        private final LocalDate periodMonth;
        private final boolean hasInsurance;
        private final List<CompSegment> compensations;
        private final List<WorkEntry> entries;
        private final long bonus;
        private final long incomeTax;
        private final long advance;
        private final int overtimePercent;
        private final BigDecimal insuranceEmployeePercent;
        private final BigDecimal insuranceEmployerPercent;

        public EmployeePayrollInput(LocalDate periodMonth, boolean hasInsurance,
                                    List<CompSegment> compensations, List<WorkEntry> entries,
                                    long bonus, long incomeTax, long advance, int overtimePercent,
                                    BigDecimal insuranceEmployeePercent, BigDecimal insuranceEmployerPercent) {
            this.periodMonth = periodMonth;
            this.hasInsurance = hasInsurance;
            this.compensations = compensations;
            this.entries = entries;
            this.bonus = bonus;
            this.incomeTax = incomeTax;
            this.advance = advance;
            this.overtimePercent = overtimePercent;
            this.insuranceEmployeePercent = insuranceEmployeePercent;
            this.insuranceEmployerPercent = insuranceEmployerPercent;
        }

        public LocalDate periodMonth() { return periodMonth; }
        public boolean hasInsurance() { return hasInsurance; }
        public List<CompSegment> compensations() { return compensations; }
        public List<WorkEntry> entries() { return entries; }
        public long bonus() { return bonus; }
        public long incomeTax() { return incomeTax; }
        public long advance() { return advance; }
        public int overtimePercent() { return overtimePercent; }
        public BigDecimal insuranceEmployeePercent() { return insuranceEmployeePercent; }
        public BigDecimal insuranceEmployerPercent() { return insuranceEmployerPercent; }
    }

    public static final class PayslipComputation {
        private final BigDecimal workedDays;
        private final BigDecimal workedHours;
        private final long basePay;
        private final long overtimePay;
        private final long allowance;
        private final long bonus;
        private final long shortTime;
        private final long insurance;
        private final long incomeTax;
        private final long advance;
        private final long employerInsurance;
        private final long grossPay;
        private final long netPay;

        public PayslipComputation(BigDecimal workedDays, BigDecimal workedHours, long basePay, long overtimePay,
                                  long allowance, long bonus, long shortTime, long insurance, long incomeTax,
                                  long advance, long employerInsurance, long grossPay, long netPay) {
            this.workedDays = workedDays;
            this.workedHours = workedHours;
            this.basePay = basePay;
            this.overtimePay = overtimePay;
            this.allowance = allowance;
            this.bonus = bonus;
            this.shortTime = shortTime;
            this.insurance = insurance;
            this.incomeTax = incomeTax;
            this.advance = advance;
            this.employerInsurance = employerInsurance;
            this.grossPay = grossPay;
            this.netPay = netPay;
        }

        public BigDecimal workedDays() { return workedDays; }
        public BigDecimal workedHours() { return workedHours; }
        public long basePay() { return basePay; }
        public long overtimePay() { return overtimePay; }
        public long allowance() { return allowance; }
        public long bonus() { return bonus; }
        public long shortTime() { return shortTime; }
        public long insurance() { return insurance; }
        public long incomeTax() { return incomeTax; }
        public long advance() { return advance; }
        public long employerInsurance() { return employerInsurance; }
        public long grossPay() { return grossPay; }
        public long netPay() { return netPay; }
        public boolean negativeNet() { return netPay < 0L; }
    }
}

package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.PayrollStatus;
import com.artisan.cafe.dto.request.CreateAdvanceRequest;
import com.artisan.cafe.dto.request.CreatePayrollPeriodRequest;
import com.artisan.cafe.dto.request.PatchPayslipRequest;
import com.artisan.cafe.dto.request.PayPayrollRequest;
import com.artisan.cafe.service.CashTransactionWriter.CashTransactionEntry;
import com.artisan.cafe.dto.response.PayrollDetailResponse;
import com.artisan.cafe.dto.response.PayrollPeriodResponse;
import com.artisan.cafe.dto.response.PayslipResponse;
import com.artisan.cafe.dto.response.PendingAttendanceWarningResponse;
import com.artisan.cafe.dto.response.SendPayslipsResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.model.Employee;
import com.artisan.cafe.model.PayrollPeriod;
import com.artisan.cafe.model.Payslip;
import com.artisan.cafe.repository.EmployeeRepository;
import com.artisan.cafe.repository.PayrollPeriodRepository;
import com.artisan.cafe.repository.PayrollReader;
import com.artisan.cafe.repository.PayslipRepository;
import com.artisan.cafe.repository.SettingReader;
import com.artisan.cafe.service.CashTransactionWriter;
import com.artisan.cafe.service.CashTransactionWriter.WriteCommand;
import com.artisan.cafe.service.PayrollService;
import com.artisan.cafe.utils.ExcelWriter;
import com.artisan.cafe.utils.PayrollCalculator;
import com.artisan.cafe.utils.PayrollCalculator.CompSegment;
import com.artisan.cafe.utils.PayrollCalculator.EmployeePayrollInput;
import com.artisan.cafe.utils.PayrollCalculator.PayslipComputation;
import com.artisan.cafe.utils.PayrollCalculator.WorkEntry;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PayrollServiceImpl implements PayrollService {

    private final PayrollPeriodRepository periods;
    private final PayslipRepository payslips;
    private final EmployeeRepository employees;
    private final PayrollReader reader;
    private final SettingReader settings;
    private final CashTransactionWriter cashWriter;
    private final EntityManager em;

    @Override
    @PreAuthorize("hasAuthority('PAYROLL_VIEW')")
    public List<PayrollPeriodResponse> listPeriods() {
        return periods.findAllByOrderByPeriodMonthDesc().stream()
                .map(p -> toPeriodResponse(p, reader.payslipsByPeriod(p.getId())))
                .toList();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public PayrollPeriodResponse createPeriod(CreatePayrollPeriodRequest request) {
        LocalDate monthFirst = request.getPeriodMonth().withDayOfMonth(1);
        if (periods.findByPeriodMonth(monthFirst).isPresent()) {
            throw new AppException(ErrorCode.PAYROLL_LOCKED, "Kỳ lương tháng " + YearMonth.from(monthFirst) + " đã tồn tại");
        }
        PayrollPeriod p = new PayrollPeriod();
        p.setPeriodMonth(monthFirst);
        p.setStatus(PayrollStatus.DRAFT.name());
        periods.saveAndFlush(p);
        return toPeriodResponse(p, List.of());
    }

    @Override
    @PreAuthorize("hasAuthority('PAYROLL_VIEW')")
    public PayrollDetailResponse getPeriod(long id) {
        PayrollPeriod p = periods.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy kỳ lương"));
        return buildDetail(p, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public PayrollDetailResponse calculate(long id) {
        PayrollPeriod p = periods.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy kỳ lương"));
        if (!PayrollStatus.DRAFT.name().equals(p.getStatus())) {
            throw new AppException(ErrorCode.PAYROLL_LOCKED, "Kỳ lương đã chốt, không thể tính lại");
        }

        YearMonth ym = YearMonth.from(p.getPeriodMonth());
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        int otPercent = settings.integer("payroll.overtime_percent", 150);
        BigDecimal bhEmp = reader.decimalSetting("payroll.insurance_employee_percent").orElse(null);
        BigDecimal bhOrg = reader.decimalSetting("payroll.insurance_employer_percent").orElse(null);

        Map<Long, List<CompSegment>> compsByEmp = reader.compensationsInMonth(start, end);
        Map<Long, List<WorkEntry>> entriesByEmp = reader.approvedWorkEntriesInMonth(start, end);
        Map<Long, Long> advancesByEmp = reader.advancesInMonth(start, end);

        List<Employee> allEmployees = employees.findAllByOrderByCodeAsc();
        boolean needsInsuranceSetting = allEmployees.stream()
                .anyMatch(e -> e.isHasInsurance() && compsByEmp.containsKey(e.getId()));
        if (needsInsuranceSetting && (bhEmp == null || bhOrg == null)) {
            throw new AppException(ErrorCode.SETTING_MISSING,
                    "Chưa cấu hình tỷ lệ bảo hiểm trong cài đặt (payroll.insurance_*_percent)");
        }

        Map<Long, Payslip> existingByEmp = new LinkedHashMap<>();
        payslips.findByPeriodIdOrderByEmployeeIdAsc(id)
                .forEach(ps -> existingByEmp.put(ps.getEmployeeId(), ps));

        List<String> negativeNetEmployees = new ArrayList<>();
        for (Employee emp : allEmployees) {
            List<CompSegment> comps = compsByEmp.getOrDefault(emp.getId(), List.of());
            List<WorkEntry> workEntries = entriesByEmp.getOrDefault(emp.getId(), List.of());
            long advance = advancesByEmp.getOrDefault(emp.getId(), 0L);

            boolean isEligible = !comps.isEmpty()
                    && (!workEntries.isEmpty() || advance > 0L || existingByEmp.containsKey(emp.getId()));
            if (!isEligible) {
                continue;
            }

            Payslip existing = existingByEmp.get(emp.getId());
            long bonus = existing != null ? existing.getBonus() : 0L;
            long tax = existing != null ? existing.getIncomeTax() : 0L;

            PayslipComputation calc = PayrollCalculator.calculate(new EmployeePayrollInput(
                    start, emp.isHasInsurance(), comps, workEntries,
                    bonus, tax, advance, otPercent, bhEmp, bhOrg));

            if (calc.negativeNet()) {
                negativeNetEmployees.add(emp.getCode() + " - " + emp.getFullName());
                continue;
            }

            Payslip target = existing != null ? existing : new Payslip();
            target.setPeriodId(id);
            target.setEmployeeId(emp.getId());
            target.setWorkedDays(calc.workedDays());
            target.setWorkedHours(calc.workedHours());
            target.setBasePay(calc.basePay());
            target.setOvertimePay(calc.overtimePay());
            target.setAllowance(calc.allowance());
            target.setBonus(calc.bonus());
            target.setShortTime(calc.shortTime());
            target.setInsurance(calc.insurance());
            target.setIncomeTax(calc.incomeTax());
            target.setAdvance(calc.advance());
            target.setEmployerInsurance(calc.employerInsurance());
            payslips.save(target);
        }
        payslips.flush();
        return buildDetail(p, negativeNetEmployees);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public PayslipResponse patchPayslip(long id, PatchPayslipRequest request) {
        Payslip ps = payslips.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu lương"));
        if (request.getBonus() != null) {
            ps.setBonus(request.getBonus());
        }
        if (request.getIncomeTax() != null) {
            ps.setIncomeTax(request.getIncomeTax());
        }
        long net = ps.getBasePay() + ps.getOvertimePay() + ps.getAllowance() + ps.getBonus()
                - ps.getShortTime() - ps.getInsurance() - ps.getIncomeTax() - ps.getAdvance();
        if (net < 0L) {
            throw new AppException(ErrorCode.PAYROLL_NEGATIVE_NET, "Thuế và khấu trừ vượt quá tổng thu nhập");
        }
        payslips.saveAndFlush(ps);
        return reader.findPayslipById(id).orElseThrow();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public PayrollDetailResponse finalizePeriod(long id, long staffId) {
        PayrollPeriod p = periods.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy kỳ lương"));
        if (!PayrollStatus.DRAFT.name().equals(p.getStatus())) {
            throw new AppException(ErrorCode.PAYROLL_LOCKED, "Kỳ lương không ở trạng thái nháp");
        }
        YearMonth ym = YearMonth.from(p.getPeriodMonth());
        List<PendingAttendanceWarningResponse> pending = reader.pendingAttendances(ym.atDay(1), ym.atEndOfMonth());
        if (!pending.isEmpty()) {
            throw new AppException(ErrorCode.ATTENDANCE_PENDING,
                    "Còn " + pending.size() + " lượt chấm công chưa duyệt trong tháng " + ym);
        }
        p.setStatus(PayrollStatus.FINALIZED.name());
        p.setFinalizedBy(staffId);
        periods.saveAndFlush(p);
        em.refresh(p);
        return buildDetail(p, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public PayrollDetailResponse payPeriod(long id, PayPayrollRequest request) {
        PayrollPeriod p = periods.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy kỳ lương"));
        if (!PayrollStatus.FINALIZED.name().equals(p.getStatus())) {
            throw new AppException(ErrorCode.PAYROLL_LOCKED, "Chỉ trả lương kỳ đã chốt");
        }
        List<PayslipResponse> slips = reader.payslipsByPeriod(id);
        for (PayslipResponse slip : slips) {
            if (slip.getNetPay() > 0L) {
                cashWriter.write(new WriteCommand(
                        request.getFund(),
                        CashDirection.OUT,
                        "PAYROLL",
                        slip.getNetPay(),
                        request.getCashShiftId(),
                        request.getRegister(),
                        null,
                        slip.getEmployeeId(),
                        null,
                        "Chi lương kỳ " + YearMonth.from(p.getPeriodMonth()) + " - " + slip.getEmployeeName(),
                        null));
            }
        }
        p.setStatus(PayrollStatus.PAID.name());
        p.setPaidAt(OffsetDateTime.now());
        periods.saveAndFlush(p);
        em.refresh(p);
        return buildDetail(p, List.of());
    }

    @Override
    @PreAuthorize("hasAuthority('PAYROLL_VIEW')")
    public byte[] exportExcel(long id) {
        PayrollPeriod p = periods.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy kỳ lương"));
        List<PayslipResponse> slips = reader.payslipsByPeriod(id);
        return ExcelWriter.writePayroll(YearMonth.from(p.getPeriodMonth()).toString(), slips);
    }

    @Override
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public void requireAdvanceAccess() {
        // Kiểm quyền cả khi phát lại kết quả đã lưu theo Idempotency-Key.
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public CashTransactionEntry createAdvance(long employeeId, CreateAdvanceRequest request) {
        Employee emp = employees.findById(employeeId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));
        return cashWriter.write(new WriteCommand(
                request.getFund(),
                CashDirection.OUT,
                "ADVANCE",
                request.getAmount(),
                request.getCashShiftId(),
                request.getRegister(),
                null,
                emp.getId(),
                null,
                request.getNote().trim(),
                null));
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public SendPayslipsResponse sendPayslips(long periodId) {
        PayrollPeriod period = periods.findForUpdate(periodId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy kỳ lương"));
        if (PayrollStatus.DRAFT.name().equals(period.getStatus())) {
            throw new AppException(ErrorCode.PAYROLL_LOCKED, "Chỉ gửi phiếu của kỳ lương đã chốt");
        }
        return new SendPayslipsResponse(reader.sendPayslips(periodId));
    }

    @Override
    public List<PayslipResponse> myPayslips(long employeeId) {
        return reader.payslipsForEmployee(employeeId);
    }

    @Override
    @Transactional
    public PayslipResponse confirmMyPayslip(long employeeId, long payslipId) {
        reader.findPayslipById(payslipId)
                .filter(ps -> ps.getEmployeeId().equals(employeeId) && ps.getSentAt() != null)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu lương"));
        reader.confirmPayslip(payslipId);
        return reader.findPayslipById(payslipId).orElseThrow();
    }

    private PayrollDetailResponse buildDetail(PayrollPeriod p, List<String> negativeNetEmployees) {
        YearMonth ym = YearMonth.from(p.getPeriodMonth());
        List<PayslipResponse> slips = reader.payslipsByPeriod(p.getId());
        List<PendingAttendanceWarningResponse> pending = reader.pendingAttendances(ym.atDay(1), ym.atEndOfMonth());
        PayrollDetailResponse detail = new PayrollDetailResponse();
        detail.setPeriod(toPeriodResponse(p, slips));
        detail.setPayslips(slips);
        detail.setPendingAttendances(pending);
        detail.setNegativeNetEmployees(negativeNetEmployees);
        return detail;
    }

    private static PayrollPeriodResponse toPeriodResponse(PayrollPeriod p, List<PayslipResponse> slips) {
        PayrollPeriodResponse r = new PayrollPeriodResponse();
        r.setId(p.getId());
        r.setPeriodMonth(p.getPeriodMonth());
        r.setStatus(p.getStatus());
        r.setFinalizedBy(p.getFinalizedBy());
        r.setFinalizedAt(p.getFinalizedAt());
        r.setPaidAt(p.getPaidAt());
        r.setTotalNetPay(slips.stream().mapToLong(PayslipResponse::getNetPay).sum());
        r.setTotalEmployerInsurance(slips.stream().mapToLong(PayslipResponse::getEmployerInsurance).sum());
        return r;
    }
}

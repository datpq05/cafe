package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.PayType;
import com.artisan.cafe.dto.response.PayslipResponse;
import com.artisan.cafe.dto.response.PendingAttendanceWarningResponse;
import com.artisan.cafe.utils.PayrollCalculator.CompSegment;
import com.artisan.cafe.utils.PayrollCalculator.WorkEntry;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PayrollReader {

    private final JdbcClient jdbc;

    public Optional<BigDecimal> decimalSetting(String key) {
        return jdbc.sql("SELECT value #>> '{}' FROM settings WHERE key = :key")
                .param("key", key)
                .query(String.class).optional()
                .filter(v -> v != null && !"null".equalsIgnoreCase(v.trim()) && !v.trim().isEmpty())
                .map(BigDecimal::new);
    }

    public List<PendingAttendanceWarningResponse> pendingAttendances(LocalDate start, LocalDate end) {
        return jdbc.sql("""
                        SELECT a.id, a.employee_id, e.code, e.full_name, a.work_date, a.check_in, a.check_out
                        FROM attendances a
                        JOIN employees e ON e.id = a.employee_id
                        WHERE a.work_date BETWEEN :start AND :end
                          AND a.status = 'OPEN'
                        ORDER BY a.work_date, e.code""")
                .param("start", start).param("end", end)
                .query((rs, i) -> {
                    PendingAttendanceWarningResponse w = new PendingAttendanceWarningResponse();
                    w.setAttendanceId(rs.getLong("id"));
                    w.setEmployeeId(rs.getLong("employee_id"));
                    w.setEmployeeCode(rs.getString("code"));
                    w.setEmployeeName(rs.getString("full_name"));
                    w.setWorkDate(rs.getObject("work_date", LocalDate.class));
                    w.setCheckIn(rs.getObject("check_in", OffsetDateTime.class));
                    w.setCheckOut(rs.getObject("check_out", OffsetDateTime.class));
                    return w;
                }).list();
    }

    public Map<Long, List<CompSegment>> compensationsInMonth(LocalDate start, LocalDate end) {
        Map<Long, List<CompSegment>> map = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT employee_id, valid_from, valid_to, pay_type, amount, standard_days, allowance
                        FROM compensations
                        WHERE valid_from <= :end
                          AND (valid_to IS NULL OR valid_to >= :start)
                        ORDER BY employee_id, valid_from ASC""")
                .param("start", start).param("end", end)
                .query((rs, i) -> {
                    long empId = rs.getLong("employee_id");
                    CompSegment seg = new CompSegment(
                            rs.getObject("valid_from", LocalDate.class),
                            rs.getObject("valid_to", LocalDate.class),
                            PayType.valueOf(rs.getString("pay_type")),
                            rs.getLong("amount"),
                            rs.getObject("standard_days", Integer.class),
                            rs.getLong("allowance"));
                    map.computeIfAbsent(empId, k -> new ArrayList<>()).add(seg);
                    return seg;
                }).list();
        return map;
    }

    public Map<Long, List<WorkEntry>> approvedWorkEntriesInMonth(LocalDate start, LocalDate end) {
        Map<Long, List<WorkEntry>> map = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT a.employee_id, a.work_date,
                               coalesce((extract(epoch FROM sa.ends_at - sa.starts_at) / 60)::int, 0) AS shift_minutes,
                               coalesce(a.worked_minutes, 0) AS worked_minutes,
                               a.overtime_minutes, a.missing_minutes, a.outside_shift
                        FROM attendances a
                        LEFT JOIN shift_assignments sa ON sa.id = a.assignment_id
                        WHERE a.work_date BETWEEN :start AND :end
                          AND a.status = 'APPROVED'
                        ORDER BY a.employee_id, a.work_date, a.check_in""")
                .param("start", start).param("end", end)
                .query((rs, i) -> {
                    long empId = rs.getLong("employee_id");
                    WorkEntry entry = new WorkEntry(
                            rs.getObject("work_date", LocalDate.class),
                            rs.getInt("shift_minutes"),
                            rs.getInt("worked_minutes"),
                            rs.getInt("overtime_minutes"),
                            rs.getInt("missing_minutes"),
                            rs.getBoolean("outside_shift"),
                            false);
                    map.computeIfAbsent(empId, k -> new ArrayList<>()).add(entry);
                    return entry;
                }).list();

        // Cộng thêm ngày nghỉ phép PAID đã duyệt
        jdbc.sql("""
                        SELECT employee_id, from_date, to_date
                        FROM leave_requests
                        WHERE status = 'APPROVED'
                          AND kind = 'PAID'
                          AND from_date <= :end
                          AND to_date >= :start""")
                .param("start", start).param("end", end)
                .query((rs, i) -> {
                    long empId = rs.getLong("employee_id");
                    LocalDate from = rs.getObject("from_date", LocalDate.class);
                    LocalDate to = rs.getObject("to_date", LocalDate.class);
                    LocalDate d = from.isBefore(start) ? start : from;
                    LocalDate limit = to.isAfter(end) ? end : to;
                    List<WorkEntry> list = map.computeIfAbsent(empId, k -> new ArrayList<>());
                    while (!d.isAfter(limit)) {
                        list.add(new WorkEntry(d, 480, 480, 0, 0, false, true));
                        d = d.plusDays(1);
                    }
                    return 1;
                }).list();
        return map;
    }

    public Map<Long, Long> advancesInMonth(LocalDate start, LocalDate end) {
        Map<Long, Long> map = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT ct.employee_id,
                               coalesce(sum(CASE ct.direction WHEN 'OUT' THEN ct.amount ELSE -ct.amount END), 0) AS net_adv
                        FROM cash_transactions ct
                        JOIN expense_categories ec ON ec.id = ct.category_id
                        WHERE ec.code = 'ADVANCE'
                          AND ct.employee_id IS NOT NULL
                          AND ct.business_date BETWEEN :start AND :end
                        GROUP BY ct.employee_id""")
                .param("start", start).param("end", end)
                .query((rs, i) -> {
                    long val = Math.max(0L, rs.getLong("net_adv"));
                    map.put(rs.getLong("employee_id"), val);
                    return val;
                }).list();
        return map;
    }

    public List<PayslipResponse> payslipsByPeriod(long periodId) {
        return jdbc.sql(PAYSLIP_SELECT + " WHERE ps.period_id = :pid ORDER BY e.code")
                .param("pid", periodId)
                .query(PayrollReader::mapPayslip).list();
    }

    public Optional<PayslipResponse> findPayslipById(long payslipId) {
        return jdbc.sql(PAYSLIP_SELECT + " WHERE ps.id = :id")
                .param("id", payslipId)
                .query(PayrollReader::mapPayslip).optional();
    }

    public List<PayslipResponse> payslipsForEmployee(long employeeId) {
        return jdbc.sql(PAYSLIP_SELECT + """
                 WHERE ps.employee_id = :empId AND ps.sent_at IS NOT NULL
                 ORDER BY pp.period_month DESC, ps.id DESC
                """)
                .param("empId", employeeId)
                .query(PayrollReader::mapPayslip).list();
    }

    public int sendPayslips(long periodId) {
        return jdbc.sql("""
                UPDATE payslips SET sent_at = now() WHERE period_id = :id AND sent_at IS NULL
                """).param("id", periodId).update();
    }

    public OffsetDateTime confirmPayslip(long payslipId) {
        return jdbc.sql("SELECT confirm_payslip(:id)")
                .param("id", payslipId)
                .query(OffsetDateTime.class).single();
    }

    private static final String PAYSLIP_SELECT = """
            SELECT ps.id, ps.period_id, pp.period_month, pp.status AS period_status,
                   ps.employee_id, e.code AS employee_code, e.full_name AS employee_name, e.position,
                   ps.worked_days, ps.worked_hours, ps.base_pay, ps.overtime_pay, ps.allowance,
                   ps.bonus, ps.short_time, ps.insurance, ps.income_tax, ps.advance,
                   ps.employer_insurance, ps.gross_pay, ps.net_pay, ps.sent_at, ps.confirmed_at
            FROM payslips ps
            JOIN payroll_periods pp ON pp.id = ps.period_id
            JOIN employees e ON e.id = ps.employee_id
            """;

    private static PayslipResponse mapPayslip(ResultSet rs, int rowNum) throws SQLException {
        PayslipResponse r = new PayslipResponse();
        r.setId(rs.getLong("id"));
        r.setPeriodId(rs.getLong("period_id"));
        r.setPeriodMonth(rs.getObject("period_month", LocalDate.class));
        r.setPeriodStatus(rs.getString("period_status"));
        r.setEmployeeId(rs.getLong("employee_id"));
        r.setEmployeeCode(rs.getString("employee_code"));
        r.setEmployeeName(rs.getString("employee_name"));
        r.setPosition(rs.getString("position"));
        r.setWorkedDays(rs.getBigDecimal("worked_days"));
        r.setWorkedHours(rs.getBigDecimal("worked_hours"));
        r.setBasePay(rs.getLong("base_pay"));
        r.setOvertimePay(rs.getLong("overtime_pay"));
        r.setAllowance(rs.getLong("allowance"));
        r.setBonus(rs.getLong("bonus"));
        r.setShortTime(rs.getLong("short_time"));
        r.setInsurance(rs.getLong("insurance"));
        r.setIncomeTax(rs.getLong("income_tax"));
        r.setAdvance(rs.getLong("advance"));
        r.setEmployerInsurance(rs.getLong("employer_insurance"));
        r.setGrossPay(rs.getLong("gross_pay"));
        r.setNetPay(rs.getLong("net_pay"));
        r.setSentAt(rs.getObject("sent_at", OffsetDateTime.class));
        r.setConfirmedAt(rs.getObject("confirmed_at", OffsetDateTime.class));
        return r;
    }
}

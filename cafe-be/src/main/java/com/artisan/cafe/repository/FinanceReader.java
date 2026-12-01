package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.dto.response.AdminCashShiftResponse;
import com.artisan.cafe.dto.response.CashTransactionResponse;
import com.artisan.cafe.dto.response.FundBalanceResponse;
import com.artisan.cafe.dto.response.ProfitReportResponse;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FinanceReader {

    private final JdbcClient jdbc;

    public List<CashTransactionResponse> listCashTransactions(LocalDate from, LocalDate to, CashFund fund,
                                                              CashDirection direction, String categoryCode,
                                                              int offset, int limit) {
        return jdbc.sql("""
                        SELECT ct.id, ct.code, ct.business_date, ct.fund, ct.direction,
                               c.code AS category_code, c.name AS category_name, c.report_group,
                               ct.amount, ct.cash_shift_id, ct.supplier_id, ct.employee_id, ct.reverses_id,
                               EXISTS (SELECT 1 FROM cash_transactions rev WHERE rev.reverses_id = ct.id) AS reversed,
                               ct.note, ct.attachment_url, e.full_name AS created_by_name, ct.created_at
                        FROM cash_transactions ct
                        JOIN expense_categories c ON c.id = ct.category_id
                        JOIN employees e ON e.id = ct.created_by
                        WHERE (:fromDate::date IS NULL OR ct.business_date >= :fromDate)
                          AND (:toDate::date IS NULL OR ct.business_date <= :toDate)
                          AND (:fund::text IS NULL OR ct.fund = :fund)
                          AND (:direction::text IS NULL OR ct.direction = :direction)
                          AND (:catCode::text IS NULL OR c.code = :catCode)
                        ORDER BY ct.created_at DESC, ct.id DESC
                        LIMIT :limit OFFSET :offset""")
                .param("fromDate", from, Types.DATE)
                .param("toDate", to, Types.DATE)
                .param("fund", fund == null ? null : fund.name(), Types.VARCHAR)
                .param("direction", direction == null ? null : direction.name(), Types.VARCHAR)
                .param("catCode", blankToNull(categoryCode), Types.VARCHAR)
                .param("limit", limit)
                .param("offset", offset)
                .query(this::mapCashTransaction)
                .list();
    }

    public long countCashTransactions(LocalDate from, LocalDate to, CashFund fund,
                                      CashDirection direction, String categoryCode) {
        return jdbc.sql("""
                        SELECT count(*)
                        FROM cash_transactions ct
                        JOIN expense_categories c ON c.id = ct.category_id
                        WHERE (:fromDate::date IS NULL OR ct.business_date >= :fromDate)
                          AND (:toDate::date IS NULL OR ct.business_date <= :toDate)
                          AND (:fund::text IS NULL OR ct.fund = :fund)
                          AND (:direction::text IS NULL OR ct.direction = :direction)
                          AND (:catCode::text IS NULL OR c.code = :catCode)""")
                .param("fromDate", from, Types.DATE)
                .param("toDate", to, Types.DATE)
                .param("fund", fund == null ? null : fund.name(), Types.VARCHAR)
                .param("direction", direction == null ? null : direction.name(), Types.VARCHAR)
                .param("catCode", blankToNull(categoryCode), Types.VARCHAR)
                .query(Long.class)
                .single();
    }

    public Optional<CashTransactionResponse> findCashTransactionById(long id) {
        return jdbc.sql("""
                        SELECT ct.id, ct.code, ct.business_date, ct.fund, ct.direction,
                               c.code AS category_code, c.name AS category_name, c.report_group,
                               ct.amount, ct.cash_shift_id, ct.supplier_id, ct.employee_id, ct.reverses_id,
                               EXISTS (SELECT 1 FROM cash_transactions rev WHERE rev.reverses_id = ct.id) AS reversed,
                               ct.note, ct.attachment_url, e.full_name AS created_by_name, ct.created_at
                        FROM cash_transactions ct
                        JOIN expense_categories c ON c.id = ct.category_id
                        JOIN employees e ON e.id = ct.created_by
                        WHERE ct.id = :id""")
                .param("id", id)
                .query(this::mapCashTransaction)
                .optional();
    }

    public Optional<String> findCashShiftRegister(long cashShiftId) {
        return jdbc.sql("SELECT register FROM cash_shifts WHERE id = :id")
                .param("id", cashShiftId)
                .query(String.class)
                .optional();
    }

    public List<FundBalanceResponse> fundBalances() {
        return jdbc.sql("SELECT fund, sales_in, sales_refund, cash_in, cash_out, balance FROM fund_balances()")
                .query((rs, rowNum) -> {
                    FundBalanceResponse f = new FundBalanceResponse();
                    f.setFund(rs.getString("fund"));
                    f.setSalesIn(rs.getLong("sales_in"));
                    f.setSalesRefund(rs.getLong("sales_refund"));
                    f.setCashIn(rs.getLong("cash_in"));
                    f.setCashOut(rs.getLong("cash_out"));
                    f.setBalance(rs.getLong("balance"));
                    return f;
                })
                .list();
    }

    public ProfitReportResponse profitByMonth(YearMonth ym) {
        LocalDate periodMonth = ym.atDay(1);
        ProfitReportResponse res = jdbc.sql("""
                        SELECT month, revenue, cogs, payroll, operating, shrinkage, other_income, profit_before_tax
                        FROM v_profit_report
                        WHERE month = :month""")
                .param("month", periodMonth)
                .query((rs, rowNum) -> {
                    ProfitReportResponse r = new ProfitReportResponse();
                    r.setMonth(ym.toString());
                    r.setPeriodMonth(rs.getObject("month", LocalDate.class));
                    r.setRevenue(rs.getLong("revenue"));
                    r.setCogs(rs.getLong("cogs"));
                    r.setPayroll(rs.getLong("payroll"));
                    r.setOperating(rs.getLong("operating"));
                    r.setShrinkage(rs.getLong("shrinkage"));
                    r.setOtherIncome(rs.getLong("other_income"));
                    r.setProfitBeforeTax(rs.getLong("profit_before_tax"));
                    return r;
                })
                .optional()
                .orElseGet(() -> {
                    ProfitReportResponse empty = new ProfitReportResponse();
                    empty.setMonth(ym.toString());
                    empty.setPeriodMonth(periodMonth);
                    return empty;
                });

        String payrollStatus = jdbc.sql("SELECT status FROM payroll_periods WHERE period_month = :month")
                .param("month", periodMonth)
                .query(String.class)
                .optional()
                .orElse("NONE");
        boolean finalized = "FINALIZED".equals(payrollStatus) || "PAID".equals(payrollStatus);
        res.setPayrollStatus(payrollStatus);
        res.setPayrollFinalized(finalized);
        if (!finalized) {
            res.setNote("Chưa chốt kỳ lương tháng " + ym + ", chi phí lương chưa được tính đầy đủ.");
        }
        return res;
    }

    public List<AdminCashShiftResponse> listCashShifts(LocalDate from, LocalDate to, String status) {
        return jdbc.sql("""
                        SELECT s.id, s.register,
                               eo.full_name AS opened_by_name,
                               ec.full_name AS closed_by_name,
                               ea.full_name AS approved_by_name,
                               s.status,
                               s.opening_cash,
                               coalesce(s.expected_cash, expected_cash(s.id))::bigint AS expected_cash,
                               s.counted_cash,
                               s.difference,
                               s.reason,
                               s.left_for_next,
                               s.opened_at,
                               s.closed_at,
                               s.approved_at
                        FROM cash_shifts s
                        JOIN employees eo ON eo.id = s.opened_by
                        LEFT JOIN employees ec ON ec.id = s.closed_by
                        LEFT JOIN employees ea ON ea.id = s.approved_by
                        WHERE (:fromDate::date IS NULL OR business_date(s.opened_at) >= :fromDate)
                          AND (:toDate::date IS NULL OR business_date(s.opened_at) <= :toDate)
                          AND (:status::text IS NULL OR s.status = :status)
                        ORDER BY s.opened_at DESC, s.id DESC""")
                .param("fromDate", from, Types.DATE)
                .param("toDate", to, Types.DATE)
                .param("status", blankToNull(status), Types.VARCHAR)
                .query((rs, rowNum) -> {
                    AdminCashShiftResponse r = new AdminCashShiftResponse();
                    r.setId(rs.getLong("id"));
                    r.setRegister(rs.getString("register"));
                    r.setOpenedByName(rs.getString("opened_by_name"));
                    r.setClosedByName(rs.getString("closed_by_name"));
                    r.setApprovedByName(rs.getString("approved_by_name"));
                    r.setStatus(rs.getString("status"));
                    r.setOpeningCash(rs.getLong("opening_cash"));
                    r.setExpectedCash(rs.getLong("expected_cash"));
                    r.setCountedCash(rs.getObject("counted_cash", Long.class));
                    r.setDifference(rs.getObject("difference", Long.class));
                    r.setReason(rs.getString("reason"));
                    r.setLeftForNext(rs.getObject("left_for_next", Long.class));
                    r.setOpenedAt(rs.getObject("opened_at", OffsetDateTime.class));
                    r.setClosedAt(rs.getObject("closed_at", OffsetDateTime.class));
                    r.setApprovedAt(rs.getObject("approved_at", OffsetDateTime.class));
                    return r;
                })
                .list();
    }

    private CashTransactionResponse mapCashTransaction(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        CashTransactionResponse r = new CashTransactionResponse();
        r.setId(rs.getLong("id"));
        r.setCode(rs.getString("code"));
        r.setBusinessDate(rs.getObject("business_date", LocalDate.class));
        r.setFund(CashFund.valueOf(rs.getString("fund")));
        r.setDirection(CashDirection.valueOf(rs.getString("direction")));
        r.setCategoryCode(rs.getString("category_code"));
        r.setCategoryName(rs.getString("category_name"));
        r.setReportGroup(rs.getString("report_group"));
        r.setAmount(rs.getLong("amount"));
        r.setCashShiftId(rs.getObject("cash_shift_id", Long.class));
        r.setSupplierId(rs.getObject("supplier_id", Long.class));
        r.setEmployeeId(rs.getObject("employee_id", Long.class));
        r.setReversesId(rs.getObject("reverses_id", Long.class));
        r.setReversed(rs.getBoolean("reversed"));
        r.setNote(rs.getString("note"));
        r.setAttachmentUrl(rs.getString("attachment_url"));
        r.setCreatedByName(rs.getString("created_by_name"));
        r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        return r;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

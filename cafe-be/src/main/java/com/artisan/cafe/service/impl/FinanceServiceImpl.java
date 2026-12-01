package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.dto.request.CreateCashTransactionRequest;
import com.artisan.cafe.dto.request.ReverseCashTransactionRequest;
import com.artisan.cafe.dto.response.AdminCashShiftResponse;
import com.artisan.cafe.dto.response.CashTransactionResponse;
import com.artisan.cafe.dto.response.FundBalanceResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProfitReportResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.repository.FinanceReader;
import com.artisan.cafe.service.CashTransactionWriter;
import com.artisan.cafe.service.CashTransactionWriter.CashTransactionEntry;
import com.artisan.cafe.service.CashTransactionWriter.WriteCommand;
import com.artisan.cafe.service.FinanceService;
import com.artisan.cafe.utils.ExcelWriter;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FinanceServiceImpl implements FinanceService {

    private static final String DEFAULT_REGISTER = "POS-1";
    private static final long MAX_RANGE_DAYS = 366L;

    private final FinanceReader reader;
    private final CashTransactionWriter writer;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CashTransactionResponse> listCashTransactions(LocalDate from, LocalDate to, CashFund fund,
                                                                      CashDirection direction, String categoryCode,
                                                                      int page, int size) {
        if (from != null && to != null) {
            validateRange(from, to);
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<CashTransactionResponse> items = reader.listCashTransactions(
                from, to, fund, direction, categoryCode, safePage * safeSize, safeSize);
        long total = reader.countCashTransactions(from, to, fund, direction, categoryCode);
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    @Override
    @Transactional
    public CashTransactionResponse createCashTransaction(CreateCashTransactionRequest request) {
        String register = resolveRegister(request.getFund(), request.getRegister());
        WriteCommand cmd = new WriteCommand(
                request.getFund(),
                request.getDirection(),
                request.getCategoryCode().trim(),
                request.getAmount(),
                null,
                register,
                request.getSupplierId(),
                null,
                null,
                request.getNote().trim(),
                request.getAttachmentUrl());
        CashTransactionEntry entry = writer.write(cmd);
        return reader.findCashTransactionById(entry.getId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu vừa tạo"));
    }

    @Override
    @Transactional
    public CashTransactionResponse reverseCashTransaction(long id, ReverseCashTransactionRequest request) {
        CashTransactionResponse original = reader.findCashTransactionById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu thu chi " + id));
        if (original.getReversesId() != null || original.isReversed()) {
            throw new AppException(ErrorCode.CASH_TX_ALREADY_REVERSED,
                    "Phiếu " + original.getCode() + " đã bị đảo hoặc là phiếu đảo");
        }
        String register = null;
        if (original.getFund() == CashFund.CASH) {
            String origReg = original.getCashShiftId() != null
                    ? reader.findCashShiftRegister(original.getCashShiftId()).orElse(DEFAULT_REGISTER)
                    : DEFAULT_REGISTER;
            register = origReg;
        }
        CashDirection reversedDir = original.getDirection() == CashDirection.IN
                ? CashDirection.OUT
                : CashDirection.IN;
        String note = request != null && request.getNote() != null && !request.getNote().isBlank()
                ? request.getNote().trim()
                : "Đảo phiếu " + original.getCode();
        WriteCommand cmd = new WriteCommand(
                original.getFund(),
                reversedDir,
                original.getCategoryCode(),
                original.getAmount(),
                null,
                register,
                original.getSupplierId(),
                original.getEmployeeId(),
                original.getId(),
                note,
                null);
        CashTransactionEntry entry = writer.write(cmd);
        return reader.findCashTransactionById(entry.getId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phiếu đảo vừa tạo"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<FundBalanceResponse> fundBalances() {
        return reader.fundBalances();
    }

    @Override
    @Transactional(readOnly = true)
    public ProfitReportResponse profitReport(YearMonth month) {
        YearMonth effective = month != null ? month : YearMonth.now();
        return reader.profitByMonth(effective);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportProfitExcel(YearMonth month) {
        ProfitReportResponse r = profitReport(month);
        List<String> headers = List.of("Khoản mục", "Số tiền", "Ghi chú");
        List<List<Object>> rows = List.of(
                List.of("Doanh thu thuần", r.getRevenue(), ""),
                List.of("Giá vốn (COGS)", r.getCogs(), ""),
                List.of("Chi phí lương", r.getPayroll(), r.isPayrollFinalized() ? "Đã chốt" : r.getNote()),
                List.of("Chi phí vận hành", r.getOperating(), ""),
                List.of("Hao hụt kho", r.getShrinkage(), ""),
                List.of("Thu nhập khác", r.getOtherIncome(), ""),
                List.of("Lợi nhuận trước thuế", r.getProfitBeforeTax(), ""));
        return ExcelWriter.writeTable("LaiLo", headers, rows);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminCashShiftResponse> listCashShifts(LocalDate from, LocalDate to, String status) {
        if (from != null && to != null) {
            validateRange(from, to);
        }
        return reader.listCashShifts(from, to, status);
    }

    private static String resolveRegister(CashFund fund, String requestedRegister) {
        if (fund != CashFund.CASH) {
            return null;
        }
        if (requestedRegister != null && !requestedRegister.isBlank()) {
            return requestedRegister.trim();
        }
        return DEFAULT_REGISTER;
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Ngày bắt đầu không được sau ngày kết thúc");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Khoảng ngày không được vượt quá 366 ngày");
        }
    }
}

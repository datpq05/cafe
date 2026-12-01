package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.dto.request.CreateCashTransactionRequest;
import com.artisan.cafe.dto.request.ReverseCashTransactionRequest;
import com.artisan.cafe.dto.response.AdminCashShiftResponse;
import com.artisan.cafe.dto.response.CashTransactionResponse;
import com.artisan.cafe.dto.response.FundBalanceResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProfitReportResponse;
import com.artisan.cafe.service.FinanceService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class FinanceController {

    private final FinanceService service;

    @GetMapping("/cash-shifts")
    public List<AdminCashShiftResponse> listCashShifts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String status) {
        return service.listCashShifts(from, to, status);
    }

    @GetMapping("/cash-transactions")
    public PageResponse<CashTransactionResponse> listCashTransactions(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) CashFund fund,
            @RequestParam(required = false) CashDirection direction,
            @RequestParam(required = false) String categoryCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listCashTransactions(from, to, fund, direction, categoryCode, page, size);
    }

    @PostMapping("/cash-transactions")
    @ResponseStatus(HttpStatus.CREATED)
    public CashTransactionResponse createCashTransaction(@Valid @RequestBody CreateCashTransactionRequest request) {
        return service.createCashTransaction(request);
    }

    @PostMapping("/cash-transactions/{id}/reverse")
    @ResponseStatus(HttpStatus.CREATED)
    public CashTransactionResponse reverseCashTransaction(
            @PathVariable long id,
            @RequestBody(required = false) ReverseCashTransactionRequest request) {
        return service.reverseCashTransaction(id, request);
    }

    @GetMapping("/funds")
    public List<FundBalanceResponse> fundBalances() {
        return service.fundBalances();
    }

    @GetMapping("/reports/profit")
    public ProfitReportResponse profit(@RequestParam(required = false) String month) {
        YearMonth ym = month == null || month.isBlank() ? null : YearMonth.parse(month.trim());
        return service.profitReport(ym);
    }
}

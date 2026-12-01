package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.dto.request.CreateCashTransactionRequest;
import com.artisan.cafe.dto.request.ReverseCashTransactionRequest;
import com.artisan.cafe.dto.response.AdminCashShiftResponse;
import com.artisan.cafe.dto.response.CashTransactionResponse;
import com.artisan.cafe.dto.response.FundBalanceResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProfitReportResponse;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

public interface FinanceService {

    PageResponse<CashTransactionResponse> listCashTransactions(LocalDate from, LocalDate to, CashFund fund,
                                                               CashDirection direction, String categoryCode,
                                                               int page, int size);

    CashTransactionResponse createCashTransaction(CreateCashTransactionRequest request);

    CashTransactionResponse reverseCashTransaction(long id, ReverseCashTransactionRequest request);

    List<FundBalanceResponse> fundBalances();

    ProfitReportResponse profitReport(YearMonth month);

    byte[] exportProfitExcel(YearMonth month);

    List<AdminCashShiftResponse> listCashShifts(LocalDate from, LocalDate to, String status);
}

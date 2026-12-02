package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.CreateAdvanceRequest;
import com.artisan.cafe.dto.request.CreatePayrollPeriodRequest;
import com.artisan.cafe.dto.request.PatchPayslipRequest;
import com.artisan.cafe.dto.request.PayPayrollRequest;
import com.artisan.cafe.service.CashTransactionWriter.CashTransactionEntry;
import com.artisan.cafe.dto.response.PayrollDetailResponse;
import com.artisan.cafe.dto.response.PayrollPeriodResponse;
import com.artisan.cafe.dto.response.PayslipResponse;
import com.artisan.cafe.dto.response.SendPayslipsResponse;
import java.util.List;

public interface PayrollService {

    List<PayrollPeriodResponse> listPeriods();

    PayrollPeriodResponse createPeriod(CreatePayrollPeriodRequest request);

    PayrollDetailResponse getPeriod(long id);

    PayrollDetailResponse calculate(long id);

    PayslipResponse patchPayslip(long id, PatchPayslipRequest request);

    PayrollDetailResponse finalizePeriod(long id, long staffId);

    PayrollDetailResponse payPeriod(long id, PayPayrollRequest request);

    byte[] exportExcel(long id);

    void requireAdvanceAccess();

    CashTransactionEntry createAdvance(long employeeId, CreateAdvanceRequest request);

    SendPayslipsResponse sendPayslips(long periodId);

    List<PayslipResponse> myPayslips(long employeeId);

    PayslipResponse confirmMyPayslip(long employeeId, long payslipId);
}

package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PayrollDetailResponse {

    private PayrollPeriodResponse period;
    private List<PayslipResponse> payslips;
    private List<PendingAttendanceWarningResponse> pendingAttendances;
    private List<String> negativeNetEmployees;
}

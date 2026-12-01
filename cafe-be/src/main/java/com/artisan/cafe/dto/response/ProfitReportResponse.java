package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import lombok.Data;

@Data
public class ProfitReportResponse {

    private String month;
    private LocalDate periodMonth;
    private long revenue;
    private long cogs;
    private long payroll;
    private long operating;
    private long shrinkage;
    private long otherIncome;
    private long profitBeforeTax;
    private String payrollStatus;
    private boolean payrollFinalized;
    private String note;
}

package com.artisan.cafe.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PayslipResponse {

    private Long id;
    private Long periodId;
    private LocalDate periodMonth;
    private String periodStatus;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private String position;
    private BigDecimal workedDays;
    private BigDecimal workedHours;
    private long basePay;
    private long overtimePay;
    private long allowance;
    private long bonus;
    private long shortTime;
    private long insurance;
    private long incomeTax;
    private long advance;
    private long employerInsurance;
    private long grossPay;
    private long netPay;
    private OffsetDateTime sentAt;
    private OffsetDateTime confirmedAt;
}

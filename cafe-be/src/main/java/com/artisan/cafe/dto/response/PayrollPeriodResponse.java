package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PayrollPeriodResponse {

    private Long id;
    private LocalDate periodMonth;
    private String status;
    private Long finalizedBy;
    private OffsetDateTime finalizedAt;
    private OffsetDateTime paidAt;
    private long totalNetPay;
    private long totalEmployerInsurance;
}

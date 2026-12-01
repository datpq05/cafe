package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CompensationResponse {

    private Long id;
    private Long employeeId;
    private LocalDate validFrom;
    private LocalDate validTo;
    private String payType;
    private long amount;
    private Integer standardDays;
    private long allowance;
}

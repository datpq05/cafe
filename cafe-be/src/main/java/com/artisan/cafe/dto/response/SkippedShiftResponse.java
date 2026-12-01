package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SkippedShiftResponse {

    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private LocalDate workDate;
    private String templateCode;
    private String reason;
}

package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LeaveRequestResponse {

    private Long id;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private LocalDate fromDate;
    private LocalDate toDate;
    private String kind;
    private String reason;
    private String status;
    private Long decidedBy;
    private OffsetDateTime createdAt;
}

package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ShiftAssignmentResponse {

    private Long id;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private String position;
    private Long templateId;
    private String templateCode;
    private String templateName;
    private LocalDate workDate;
    private OffsetDateTime startsAt;
    private OffsetDateTime endsAt;
    private String status;
}

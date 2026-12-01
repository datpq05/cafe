package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AttendanceResponse {

    private Long id;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private Long assignmentId;
    private String templateCode;
    private OffsetDateTime shiftStartsAt;
    private OffsetDateTime shiftEndsAt;
    private LocalDate workDate;
    private OffsetDateTime checkIn;
    private OffsetDateTime checkOut;
    private Integer workedMinutes;
    private int missingMinutes;
    private int overtimeMinutes;
    private Long overtimeApprovedBy;
    private String method;
    private String editReason;
    private boolean outsideShift;
    private String ip;
    private String status;
    private Long approvedBy;
    private OffsetDateTime createdAt;
}

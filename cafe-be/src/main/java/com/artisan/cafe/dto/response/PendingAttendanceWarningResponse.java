package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PendingAttendanceWarningResponse {

    private Long attendanceId;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private LocalDate workDate;
    private OffsetDateTime checkIn;
    private OffsetDateTime checkOut;
}

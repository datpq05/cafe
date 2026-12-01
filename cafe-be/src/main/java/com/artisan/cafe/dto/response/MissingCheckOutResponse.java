package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MissingCheckOutResponse {

    private Long attendanceId;
    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private OffsetDateTime checkIn;
}

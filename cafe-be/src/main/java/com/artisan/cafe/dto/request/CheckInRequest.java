package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.AttendanceMethod;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CheckInRequest {

    private AttendanceMethod method;
}

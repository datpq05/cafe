package com.artisan.cafe.dto.request;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TerminateEmployeeRequest {

    private LocalDate terminatedOn;
}

package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ScheduleWeekResponse {

    private LocalDate weekStart;
    private LocalDate weekEnd;
    private List<ShiftAssignmentResponse> assignments;
    private List<UnderstaffedWarningResponse> understaffedWarnings;
}

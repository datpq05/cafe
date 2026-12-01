package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ScheduleCellRequest {

    @NotNull
    private Long employeeId;
    @NotNull
    private LocalDate date;
    private String templateCode;
    private Long assignmentId;
}

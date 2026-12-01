package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.LeaveKind;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateLeaveRequest {

    @NotNull
    private LocalDate fromDate;
    @NotNull
    private LocalDate toDate;
    @NotNull
    private LeaveKind kind;
    private String reason;
}

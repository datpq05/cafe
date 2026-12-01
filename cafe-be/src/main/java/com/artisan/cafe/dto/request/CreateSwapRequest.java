package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateSwapRequest {

    @NotNull
    private Long assignmentId;
    @NotNull
    private Long swapWithEmployeeId;
}

package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OvertimeRequest {

    @Min(0)
    private int overtimeMinutes;
}

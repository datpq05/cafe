package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PatchPayslipRequest {

    @Min(0)
    private Long bonus;
    @Min(0)
    private Long incomeTax;
}

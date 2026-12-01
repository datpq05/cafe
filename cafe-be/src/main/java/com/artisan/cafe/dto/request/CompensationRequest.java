package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.PayType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CompensationRequest {

    @NotNull
    private LocalDate validFrom;
    @NotNull
    private PayType payType;
    @NotNull
    @Positive
    private Long amount;
    private Integer standardDays;
    @Min(0)
    private long allowance;
}

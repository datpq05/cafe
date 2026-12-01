package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.CashFund;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateAdvanceRequest {

    @NotNull
    private CashFund fund;
    @Positive
    private long amount;
    private Long cashShiftId;
    private String register;
    @NotBlank
    private String note;
}

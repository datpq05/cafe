package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.CashFund;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PayPayrollRequest {

    @NotNull
    private CashFund fund;
    private Long cashShiftId;
    private String register;
}

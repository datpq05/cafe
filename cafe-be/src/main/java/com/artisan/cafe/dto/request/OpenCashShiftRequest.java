package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OpenCashShiftRequest {

    private String register;
    @NotNull(message = "Cần nhập tiền đầu ca")
    @Min(value = 0, message = "Tiền đầu ca không được âm")
    private Long openingCash;
    private Boolean clockIn;
}

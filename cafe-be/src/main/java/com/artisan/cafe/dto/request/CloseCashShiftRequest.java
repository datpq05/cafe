package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CloseCashShiftRequest {

    @NotNull(message = "Cần nhập tiền thực đếm")
    @Min(value = 0, message = "Tiền thực đếm không được âm")
    private Long countedCash;
    private String reason;
    @Min(value = 0, message = "Tiền để lại ca sau không được âm")
    private Long leftForNext;
    private Long handedTo;
}

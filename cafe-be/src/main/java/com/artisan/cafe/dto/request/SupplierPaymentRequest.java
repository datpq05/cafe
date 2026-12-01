package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.CashFund;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SupplierPaymentRequest {

    @NotNull(message = "Cần nhập số tiền trả")
    @Min(value = 1, message = "Số tiền phải lớn hơn 0")
    private Long amount;

    @NotNull(message = "Cần chọn nguồn tiền")
    private CashFund fund;

    private Long cashShiftId;
    private String register;

    @NotBlank(message = "Cần ghi diễn giải")
    private String note;
}

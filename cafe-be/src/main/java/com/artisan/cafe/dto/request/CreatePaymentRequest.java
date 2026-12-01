package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.PaymentMethod;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreatePaymentRequest {

    @NotNull(message = "Cần chọn hình thức thanh toán")
    private PaymentMethod method;
    @NotNull(message = "Cần nhập số tiền")
    @Min(value = 1, message = "Số tiền phải lớn hơn 0")
    private Long amount;
    @Min(value = 0, message = "Tiền khách đưa không được âm")
    private Long tendered;
    private String register;
}

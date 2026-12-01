package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateVnpayRequest {

    @Min(value = 1, message = "Số tiền phải lớn hơn 0")
    private Long amount;
}

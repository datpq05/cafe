package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ManualDiscountRequest {

    @NotNull(message = "Cần nhập số tiền giảm")
    @Min(value = 1, message = "Số tiền giảm phải lớn hơn 0")
    private Long amount;

    @NotBlank(message = "Cần ghi lý do giảm giá")
    @Size(max = 500, message = "Lý do quá dài")
    private String reason;

    private UUID approvalToken;
}

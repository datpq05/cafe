package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.PaymentMethod;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RefundRequest {

    @NotNull(message = "Cần nhập số tiền hoàn")
    @Min(value = 1, message = "Số tiền hoàn phải lớn hơn 0")
    private Long amount;

    private Long orderItemId;

    @NotBlank(message = "Cần ghi lý do hoàn tiền")
    @Size(max = 500, message = "Lý do quá dài")
    private String reason;

    @NotNull(message = "Cần chọn hình thức hoàn tiền")
    private PaymentMethod method;

    private UUID approvalToken;

    private String register;
}

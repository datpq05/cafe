package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Trường để trống thì giữ nguyên. */
@Getter
@Setter
public class UpdateOrderItemRequest {

    @Min(value = 1, message = "Số lượng tối thiểu là 1")
    @Max(value = 999, message = "Số lượng quá lớn")
    private Integer quantity;

    @Size(max = 500, message = "Ghi chú quá dài")
    private String note;
}

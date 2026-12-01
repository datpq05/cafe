package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SplitPartRequest {

    @NotNull(message = "Chọn dòng món")
    private Long itemId;

    @NotNull(message = "Nhập số lượng tách")
    @Min(value = 1, message = "Số lượng tối thiểu là 1")
    @Max(value = 999, message = "Số lượng quá lớn")
    private Integer quantity;
}

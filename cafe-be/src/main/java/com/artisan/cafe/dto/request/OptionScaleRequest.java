package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OptionScaleRequest {

    @NotNull(message = "Cần chọn nguyên liệu")
    private Long ingredientId;

    @NotNull(message = "Cần nhập tỷ lệ phần trăm")
    @Min(value = 0, message = "Tỷ lệ từ 0 đến 300%")
    @Max(value = 300, message = "Tỷ lệ từ 0 đến 300%")
    private Integer percent;
}

package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OptionRecipeLineRequest {

    @NotNull(message = "Cần chọn nguyên liệu")
    private Long ingredientId;

    @NotNull(message = "Cần nhập định lượng")
    @DecimalMin(value = "0.001", message = "Định lượng phải lớn hơn 0")
    private BigDecimal quantity;
}

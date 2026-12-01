package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.IngredientKind;
import com.artisan.cafe.common.enums.IngredientUnit;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class IngredientRequest {

    @NotBlank(message = "Mã nguyên liệu không được trống")
    @Size(max = 100, message = "Mã nguyên liệu quá dài")
    private String code;

    @NotBlank(message = "Tên nguyên liệu không được trống")
    @Size(max = 200, message = "Tên nguyên liệu quá dài")
    private String name;

    @NotNull(message = "Cần chọn loại nguyên liệu")
    private IngredientKind kind;

    @NotNull(message = "Cần chọn đơn vị kho")
    private IngredientUnit unit;

    @DecimalMin(value = "0", message = "Tồn tối thiểu không được âm")
    private BigDecimal minStock = BigDecimal.ZERO;

    @DecimalMin(value = "0", message = "Định mức hao hụt không được âm")
    private BigDecimal wasteLimitPercent = BigDecimal.ZERO;

    private Boolean active = Boolean.TRUE;
    private BigDecimal onHand;
    private Long stockValue;
}

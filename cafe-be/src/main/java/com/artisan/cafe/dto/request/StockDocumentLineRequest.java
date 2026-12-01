package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockDocumentLineRequest {

    private Long id;

    @NotNull(message = "Cần chọn nguyên liệu")
    private Long ingredientId;

    private Long purchaseUnitId;
    private BigDecimal quantity;

    @Min(value = 0, message = "Đơn giá không được âm")
    private Long unitPrice;

    private String lotCode;
    private LocalDate expiresOn;
    private BigDecimal actualQuantity;
    private String reason;
}

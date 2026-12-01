package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PurchaseUnitItemRequest {

    private Long id;

    @NotBlank(message = "Tên đơn vị nhập không được trống")
    @Size(max = 100, message = "Tên đơn vị nhập quá dài")
    private String name;

    @NotNull(message = "Cần nhập hệ số quy đổi")
    @DecimalMin(value = "0.001", message = "Hệ số quy đổi phải lớn hơn 0")
    private BigDecimal factor;
}

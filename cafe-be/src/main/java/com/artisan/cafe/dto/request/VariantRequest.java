package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VariantRequest {

    private Long id;

    @NotBlank(message = "Tên size không được trống")
    @Size(max = 100, message = "Tên size quá dài")
    private String name;

    @NotNull(message = "Cần nhập giá bán")
    @Min(value = 0, message = "Giá bán không được âm")
    private Long price;

    private Boolean active = Boolean.TRUE;
}

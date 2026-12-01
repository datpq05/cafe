package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SupplierRequest {

    @NotBlank(message = "Tên nhà cung cấp không được trống")
    @Size(max = 200, message = "Tên nhà cung cấp quá dài")
    private String name;

    private String phone;
    private String taxCode;
    private String supplies;

    @Min(value = 0, message = "Số ngày công nợ không được âm")
    private int paymentTermDays;

    private Boolean active = Boolean.TRUE;
}

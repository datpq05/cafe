package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerRegisterVerifyRequest {
    @NotBlank(message = "Số điện thoại không được trống")
    private String phone;
    @NotBlank(message = "Email không được trống")
    @Email(message = "Email không hợp lệ")
    private String email;
    @NotBlank(message = "Mã xác thực không được trống")
    @Pattern(regexp = "\\d{6}", message = "Mã xác thực phải gồm 6 chữ số")
    private String code;
}

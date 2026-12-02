package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerActivateRequest {
    @NotBlank(message = "Số điện thoại không được trống")
    private String phone;
    @NotBlank(message = "Mã xác thực không được trống")
    @Pattern(regexp = "\\d{6}", message = "Mã xác thực phải gồm 6 chữ số")
    private String code;
    @NotBlank(message = "Mật khẩu không được trống")
    @Size(min = 8, message = "Mật khẩu tối thiểu 8 ký tự")
    private String password;
}

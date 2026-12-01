package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginRequest {

    @NotBlank(message = "Nhập tên đăng nhập")
    @Size(max = 100, message = "Tên đăng nhập quá dài")
    private String username;

    @NotBlank(message = "Nhập mật khẩu")
    @Size(max = 72, message = "Mật khẩu tối đa 72 ký tự")
    private String password;
}

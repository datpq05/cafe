package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PosCustomerCreateRequest {

    @NotBlank
    private String fullName;
    @NotBlank
    private String phone;
    @Email
    private String email;
}

package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerOtpVerifyRequest {

    @NotBlank
    private String phone;
    @NotBlank
    private String otp;
    private String fullName;
}

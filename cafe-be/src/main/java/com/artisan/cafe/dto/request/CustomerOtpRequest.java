package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.OtpPurpose;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerOtpRequest {

    @NotBlank
    private String phone;
    private OtpPurpose purpose;
}

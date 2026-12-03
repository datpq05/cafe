package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VerifyCounterActivationRequest {
    @NotBlank
    @Pattern(regexp = "\\d{6}")
    private String code;
}

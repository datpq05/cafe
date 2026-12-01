package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SetPinRequest {

    @NotBlank
    @Pattern(regexp = "^\\d{4,6}$", message = "PIN phải gồm 4 đến 6 chữ số")
    private String pin;
}

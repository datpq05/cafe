package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerActivateLinkRequest {
    @NotBlank
    @Pattern(regexp = "0\\d{9}")
    private String phone;
    @NotBlank
    @Pattern(regexp = "[A-Za-z0-9_-]{43}")
    private String token;
    @NotBlank
    @Size(min = 8)
    private String password;
}

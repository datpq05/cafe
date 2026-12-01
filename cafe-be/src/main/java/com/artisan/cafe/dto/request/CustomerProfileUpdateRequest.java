package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerProfileUpdateRequest {

    @NotBlank
    private String fullName;
    private String phone;
    private String email;
    private String avatarUrl;
    private LocalDate birthday;
    private String address;
    private String taxCode;
    private String companyName;
}

package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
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
    @PastOrPresent
    private LocalDate birthday;
    private String address;
    private String taxCode;
    private String companyName;
    @Email
    @Size(max = 254)
    private String invoiceEmail;
}

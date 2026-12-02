package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerProfileResponse {

    private Long id;
    private String fullName;
    private String phone;
    private String email;
    private String avatarUrl;
    private LocalDate birthday;
    private String address;
    private String taxCode;
    private String companyName;
    private String invoiceEmail;
    private long unreadNotificationCount;
    private long pointsBalance;
    private long totalSpent;
    private String tierCode;
    private String tierName;
    private int tierDiscountPercent;
    private boolean isActive;
    private boolean hasPassword;
    private boolean activated;
    private boolean registeredByStaff;
    private Boolean activationEmailSent;
}

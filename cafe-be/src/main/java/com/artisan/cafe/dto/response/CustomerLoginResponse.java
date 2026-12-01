package com.artisan.cafe.dto.response;

import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerLoginResponse {

    private String accessToken;
    private Instant expiresAt;
    private CustomerProfileResponse customer;
}

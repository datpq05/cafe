package com.artisan.cafe.auth.dto;

import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginResponse {

    private String accessToken;
    private Instant expiresAt;
    private EmployeeResponse employee;
}

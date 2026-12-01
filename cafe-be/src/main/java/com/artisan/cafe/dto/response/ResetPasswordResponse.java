package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResetPasswordResponse {

    private Long employeeId;
    private String temporaryPassword;
    private boolean mustChangePassword;
}

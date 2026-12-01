package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmployeeDetailResponse {

    private Long id;
    private String code;
    private String fullName;
    private String phone;
    private String email;
    private String position;
    private String employmentType;
    private String status;
    private String username;
    private boolean hasInsurance;
    private LocalDate hiredOn;
    private LocalDate terminatedOn;
    private boolean mustChangePassword;
    private List<RoleSummaryResponse> roles;
    private String temporaryPassword;
}

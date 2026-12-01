package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.EmployeeStatus;
import com.artisan.cafe.common.enums.EmploymentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmployeeUpdateRequest {

    @NotBlank
    private String fullName;
    private String phone;
    private String email;
    @NotBlank
    private String position;
    @NotNull
    private EmploymentType employmentType;
    private EmployeeStatus status;
    private boolean hasInsurance;
    @NotEmpty
    private List<Long> roleIds;
}

package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmployeeResponse {

    private Long id;
    private String code;
    private String fullName;
    private String position;
    private boolean mustChangePassword;
    private List<String> permissions;
}

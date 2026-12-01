package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RolePermissionItemRequest {

    @NotBlank
    private String permissionCode;
    private boolean requiresPin;
}

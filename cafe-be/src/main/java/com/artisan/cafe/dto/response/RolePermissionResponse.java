package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RolePermissionResponse {

    private String permissionCode;
    private String permissionName;
    private boolean requiresPin;
}

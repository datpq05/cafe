package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RoleResponse {

    private Long id;
    private String code;
    private String name;
    private List<RolePermissionResponse> permissions;
}

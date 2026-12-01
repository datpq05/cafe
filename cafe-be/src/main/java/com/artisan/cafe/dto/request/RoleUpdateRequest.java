package com.artisan.cafe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RoleUpdateRequest {

    @NotBlank
    private String name;
    @NotNull
    @Valid
    private List<RolePermissionItemRequest> permissions;
}

package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.RoleCreateRequest;
import com.artisan.cafe.dto.request.RoleUpdateRequest;
import com.artisan.cafe.dto.response.PermissionResponse;
import com.artisan.cafe.dto.response.RoleResponse;
import java.util.List;

public interface RoleService {

    List<RoleResponse> listRoles();

    RoleResponse createRole(RoleCreateRequest request);

    RoleResponse updateRole(long id, RoleUpdateRequest request);

    List<PermissionResponse> listPermissions();
}

package com.artisan.cafe.controller;

import com.artisan.cafe.dto.request.RoleCreateRequest;
import com.artisan.cafe.dto.request.RoleUpdateRequest;
import com.artisan.cafe.dto.response.PermissionResponse;
import com.artisan.cafe.dto.response.RoleResponse;
import com.artisan.cafe.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Vai trò & Phân quyền")
public class RoleController {

    private final RoleService service;

    @GetMapping("/api/admin/roles")
    @Operation(summary = "Danh sách vai trò và phân quyền")
    public List<RoleResponse> listRoles() {
        return service.listRoles();
    }

    @PostMapping("/api/admin/roles")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo vai trò mới")
    public RoleResponse createRole(@Valid @RequestBody RoleCreateRequest request) {
        return service.createRole(request);
    }

    @PutMapping("/api/admin/roles/{id}")
    @Operation(summary = "Cập nhật phân quyền của vai trò")
    public RoleResponse updateRole(@PathVariable long id, @Valid @RequestBody RoleUpdateRequest request) {
        return service.updateRole(id, request);
    }

    @GetMapping("/api/admin/permissions")
    @Operation(summary = "Danh mục mã quyền hệ thống")
    public List<PermissionResponse> listPermissions() {
        return service.listPermissions();
    }
}

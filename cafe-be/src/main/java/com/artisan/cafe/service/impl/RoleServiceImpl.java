package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.dto.request.RoleCreateRequest;
import com.artisan.cafe.dto.request.RolePermissionItemRequest;
import com.artisan.cafe.dto.request.RoleUpdateRequest;
import com.artisan.cafe.dto.response.PermissionResponse;
import com.artisan.cafe.dto.response.RoleResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.HrMapper;
import com.artisan.cafe.model.Role;
import com.artisan.cafe.repository.HrAdminReader;
import com.artisan.cafe.repository.RoleRepository;
import com.artisan.cafe.service.RoleService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoleServiceImpl implements RoleService {

    private final RoleRepository roles;
    private final HrAdminReader reader;
    private final HrMapper mapper;

    @Override
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public List<RoleResponse> listRoles() {
        return roles.findAllByOrderByIdAsc().stream()
                .map(this::toRoleResponse).toList();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public RoleResponse createRole(RoleCreateRequest request) {
        List<Map.Entry<String, Boolean>> perms = normalizeAndValidatePermissions(request.getPermissions());
        Role role = new Role();
        role.setCode(request.getCode().trim().toUpperCase());
        role.setName(request.getName().trim());
        roles.saveAndFlush(role);
        reader.replaceRolePermissions(role.getId(), perms);
        return toRoleResponse(role);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public RoleResponse updateRole(long id, RoleUpdateRequest request) {
        Role role = roles.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy vai trò"));
        List<Map.Entry<String, Boolean>> perms = normalizeAndValidatePermissions(request.getPermissions());

        boolean hadDirectAdmin = reader.roleGrantsDirectAdmin(id);
        boolean willHaveDirectAdmin = perms.stream()
                .anyMatch(e -> "USER_MANAGE".equals(e.getKey()) && !e.getValue());
        if (hadDirectAdmin && !willHaveDirectAdmin && reader.countActiveAdminsWithoutRole(id) == 0) {
            throw new AppException(ErrorCode.LAST_ADMIN, "Không thể gỡ quyền quản trị cuối cùng");
        }

        role.setName(request.getName().trim());
        roles.saveAndFlush(role);
        reader.replaceRolePermissions(id, perms);
        return toRoleResponse(role);
    }

    @Override
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public List<PermissionResponse> listPermissions() {
        return reader.allPermissions();
    }

    private RoleResponse toRoleResponse(Role role) {
        RoleResponse res = mapper.toRoleResponse(role);
        res.setPermissions(reader.permissionsForRole(role.getId()));
        return res;
    }

    private List<Map.Entry<String, Boolean>> normalizeAndValidatePermissions(List<RolePermissionItemRequest> items) {
        Set<String> validCodes = reader.allPermissions().stream()
                .map(PermissionResponse::getCode).collect(Collectors.toSet());
        Map<String, Boolean> merged = new LinkedHashMap<>();
        for (RolePermissionItemRequest item : items) {
            String code = item.getPermissionCode().trim().toUpperCase();
            if (!validCodes.contains(code)) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Quyền không tồn tại: " + code);
            }
            merged.put(code, item.isRequiresPin());
        }
        return new ArrayList<>(merged.entrySet());
    }
}

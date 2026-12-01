package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.CompensationResponse;
import com.artisan.cafe.dto.response.EmployeeDetailResponse;
import com.artisan.cafe.dto.response.RoleResponse;
import com.artisan.cafe.dto.response.RoleSummaryResponse;
import com.artisan.cafe.model.Compensation;
import com.artisan.cafe.model.Employee;
import com.artisan.cafe.model.Role;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface HrMapper {

    @Mapping(target = "roles", source = "roles")
    @Mapping(target = "temporaryPassword", source = "temporaryPassword")
    EmployeeDetailResponse toEmployeeDetail(Employee employee, List<RoleSummaryResponse> roles, String temporaryPassword);

    CompensationResponse toCompensationResponse(Compensation compensation);

    @Mapping(target = "permissions", ignore = true)
    RoleResponse toRoleResponse(Role role);
}

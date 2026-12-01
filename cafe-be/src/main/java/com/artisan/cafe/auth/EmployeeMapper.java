package com.artisan.cafe.auth;

import com.artisan.cafe.auth.dto.EmployeeResponse;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface EmployeeMapper {

    @Mapping(target = "permissions", source = "permissions")
    EmployeeResponse toResponse(Employee employee, List<String> permissions);
}

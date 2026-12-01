package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.EmployeeResponse;
import com.artisan.cafe.model.Employee;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface EmployeeMapper {

    @Mapping(target = "permissions", source = "permissions")
    EmployeeResponse toResponse(Employee employee, List<String> permissions);
}

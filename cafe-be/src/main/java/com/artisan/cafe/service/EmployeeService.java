package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.ChangePasswordRequest;
import com.artisan.cafe.dto.request.CompensationRequest;
import com.artisan.cafe.dto.request.EmployeeCreateRequest;
import com.artisan.cafe.dto.request.EmployeeUpdateRequest;
import com.artisan.cafe.dto.request.SetPinRequest;
import com.artisan.cafe.dto.request.TerminateEmployeeRequest;
import com.artisan.cafe.dto.response.CompensationResponse;
import com.artisan.cafe.dto.response.EmployeeDetailResponse;
import com.artisan.cafe.dto.response.ResetPasswordResponse;
import java.util.List;

public interface EmployeeService {

    List<EmployeeDetailResponse> list(String status, String search);

    EmployeeDetailResponse create(EmployeeCreateRequest request);

    EmployeeDetailResponse update(long id, EmployeeUpdateRequest request);

    ResetPasswordResponse resetPassword(long id);

    EmployeeDetailResponse terminate(long id, TerminateEmployeeRequest request);

    List<CompensationResponse> listCompensations(long employeeId);

    CompensationResponse addCompensation(long employeeId, CompensationRequest request);

    void changeMyPassword(long employeeId, ChangePasswordRequest request);

    void setMyPin(long employeeId, SetPinRequest request);
}

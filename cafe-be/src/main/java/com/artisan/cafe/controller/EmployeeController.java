package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.ChangePasswordRequest;
import com.artisan.cafe.dto.request.CompensationRequest;
import com.artisan.cafe.dto.request.EmployeeCreateRequest;
import com.artisan.cafe.dto.request.EmployeeUpdateRequest;
import com.artisan.cafe.dto.request.SetPinRequest;
import com.artisan.cafe.dto.request.TerminateEmployeeRequest;
import com.artisan.cafe.dto.response.CompensationResponse;
import com.artisan.cafe.dto.response.EmployeeDetailResponse;
import com.artisan.cafe.dto.response.ResetPasswordResponse;
import com.artisan.cafe.service.EmployeeService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Nhân viên & Lương cơ bản")
public class EmployeeController {

    private final EmployeeService service;

    @GetMapping("/api/admin/employees")
    @Operation(summary = "Danh sách nhân viên")
    public List<EmployeeDetailResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search) {
        return service.list(status, search);
    }

    @PostMapping("/api/admin/employees")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo nhân viên và cấp mật khẩu tạm một lần")
    public EmployeeDetailResponse create(@Valid @RequestBody EmployeeCreateRequest request) {
        return service.create(request);
    }

    @PutMapping("/api/admin/employees/{id}")
    @Operation(summary = "Cập nhật thông tin và vai trò nhân viên")
    public EmployeeDetailResponse update(@PathVariable long id, @Valid @RequestBody EmployeeUpdateRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/api/admin/employees/{id}/reset-password")
    @Operation(summary = "Đặt lại mật khẩu tạm và buộc đổi khi đăng nhập")
    public ResetPasswordResponse resetPassword(@PathVariable long id) {
        return service.resetPassword(id);
    }

    @PostMapping("/api/admin/employees/{id}/terminate")
    @Operation(summary = "Cho nhân viên nghỉ việc và hủy ca chưa tới")
    public EmployeeDetailResponse terminate(@PathVariable long id,
                                            @RequestBody(required = false) TerminateEmployeeRequest request) {
        return service.terminate(id, request);
    }

    @GetMapping("/api/admin/employees/{id}/compensations")
    @Operation(summary = "Lịch sử mức lương của nhân viên")
    public List<CompensationResponse> listCompensations(@PathVariable long id) {
        return service.listCompensations(id);
    }

    @PostMapping("/api/admin/employees/{id}/compensations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Thêm mức lương mới và đóng mức lương cũ")
    public CompensationResponse addCompensation(@PathVariable long id,
                                              @Valid @RequestBody CompensationRequest request) {
        return service.addCompensation(id, request);
    }

    @PutMapping("/api/me/password")
    @Operation(summary = "Nhân viên tự đổi mật khẩu")
    public void changeMyPassword(@Valid @RequestBody ChangePasswordRequest request) {
        service.changeMyPassword(CurrentUser.staffId(), request);
    }

    @PutMapping("/api/me/pin")
    @Operation(summary = "Nhân viên tự đặt mã PIN")
    public void setMyPin(@Valid @RequestBody SetPinRequest request) {
        service.setMyPin(CurrentUser.staffId(), request);
    }
}

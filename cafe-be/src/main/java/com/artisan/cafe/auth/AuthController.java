package com.artisan.cafe.auth;

import com.artisan.cafe.auth.dto.EmployeeResponse;
import com.artisan.cafe.auth.dto.LoginRequest;
import com.artisan.cafe.auth.dto.LoginResponse;
import com.artisan.cafe.common.error.ApiError;
import com.artisan.cafe.common.error.NotFoundException;
import com.artisan.cafe.common.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.LockedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService service;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }

    @ExceptionHandler(LockedException.class)
    @ResponseStatus(HttpStatus.LOCKED)
    ApiError loginLocked(LockedException e) {
        return ApiError.of("LOGIN_LOCKED", e.getMessage());
    }

    @GetMapping("/me")
    public EmployeeResponse me() {
        return service.me(CurrentUser.employeeId().orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên")));
    }
}

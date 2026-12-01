package com.artisan.cafe.auth;

import com.artisan.cafe.auth.dto.EmployeeResponse;
import com.artisan.cafe.auth.dto.LoginRequest;
import com.artisan.cafe.auth.dto.LoginResponse;
import com.artisan.cafe.common.security.CurrentUser;
import com.artisan.cafe.common.error.NotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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

    @GetMapping("/me")
    public EmployeeResponse me() {
        return service.me(CurrentUser.employeeId().orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên")));
    }
}

package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.LoginRequest;
import com.artisan.cafe.dto.response.EmployeeResponse;
import com.artisan.cafe.dto.response.LoginResponse;

public interface AuthService {

    LoginResponse login(LoginRequest request);

    EmployeeResponse me(long id);
}

package com.artisan.cafe.controller;

import com.artisan.cafe.dto.request.CustomerLoginRequest;
import com.artisan.cafe.dto.request.CustomerOtpRequest;
import com.artisan.cafe.dto.request.CustomerOtpVerifyRequest;
import com.artisan.cafe.dto.request.CustomerPasswordResetRequest;
import com.artisan.cafe.dto.response.CustomerLoginResponse;
import com.artisan.cafe.dto.response.OtpSentResponse;
import com.artisan.cafe.service.CustomerAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer/auth")
@RequiredArgsConstructor
@Tag(name = "Đăng nhập khách hàng")
public class CustomerAuthController {

    private final CustomerAuthService service;

    @PostMapping("/otp")
    @Operation(summary = "Yêu cầu mã OTP đăng nhập hoặc đặt lại mật khẩu")
    public OtpSentResponse requestOtp(@Valid @RequestBody CustomerOtpRequest request) {
        return service.requestOtp(request);
    }

    @PostMapping("/otp/verify")
    @Operation(summary = "Xác nhận OTP và nhận token khách hàng")
    public CustomerLoginResponse verifyOtp(@Valid @RequestBody CustomerOtpVerifyRequest request) {
        return service.verifyOtp(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Đăng nhập bằng số điện thoại và mật khẩu")
    public CustomerLoginResponse login(@Valid @RequestBody CustomerLoginRequest request) {
        return service.login(request);
    }

    @PostMapping("/password/reset")
    @Operation(summary = "Đặt lại mật khẩu bằng OTP")
    public void resetPassword(@Valid @RequestBody CustomerPasswordResetRequest request) {
        service.resetPassword(request);
    }
}

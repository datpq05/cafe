package com.artisan.cafe.controller;

import com.artisan.cafe.dto.request.CustomerLoginRequest;
import com.artisan.cafe.dto.request.CustomerOtpRequest;
import com.artisan.cafe.dto.request.CustomerOtpVerifyRequest;
import com.artisan.cafe.dto.request.CustomerPasswordResetRequest;
import com.artisan.cafe.dto.request.CustomerRegisterRequest;
import com.artisan.cafe.dto.request.CustomerRegisterVerifyRequest;
import com.artisan.cafe.dto.request.CustomerActivateRequest;
import com.artisan.cafe.dto.request.CustomerActivateLinkRequest;
import com.artisan.cafe.dto.response.CodeSentResponse;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/customer/auth")
@RequiredArgsConstructor
@Tag(name = "Đăng nhập khách hàng")
public class CustomerAuthController {

    private final CustomerAuthService service;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Đăng ký tài khoản khách và gửi mã qua email")
    public CodeSentResponse register(@Valid @RequestBody CustomerRegisterRequest request) {
        return service.register(request);
    }

    @PostMapping("/register/verify")
    @Operation(summary = "Xác nhận đăng ký và nhận token khách hàng")
    public CustomerLoginResponse verifyRegistration(@Valid @RequestBody CustomerRegisterVerifyRequest request) {
        return service.verifyRegistration(request);
    }

    @PostMapping("/activate")
    @Operation(summary = "Kích hoạt tài khoản khách được tạo tại quầy")
    public CustomerLoginResponse activate(@Valid @RequestBody CustomerActivateRequest request) {
        return service.activate(request);
    }

    @PostMapping("/activate-link")
    @Operation(summary = "Kích hoạt tài khoản bằng liên kết một lần")
    public CustomerLoginResponse activateLink(@Valid @RequestBody CustomerActivateLinkRequest request) {
        return service.activateLink(request);
    }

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

package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.CustomerLoginRequest;
import com.artisan.cafe.dto.request.CustomerOtpRequest;
import com.artisan.cafe.dto.request.CustomerOtpVerifyRequest;
import com.artisan.cafe.dto.request.CustomerPasswordResetRequest;
import com.artisan.cafe.dto.response.CustomerLoginResponse;
import com.artisan.cafe.dto.response.OtpSentResponse;

public interface CustomerAuthService {

    OtpSentResponse requestOtp(CustomerOtpRequest request);

    CustomerLoginResponse verifyOtp(CustomerOtpVerifyRequest request);

    CustomerLoginResponse login(CustomerLoginRequest request);

    void resetPassword(CustomerPasswordResetRequest request);
}

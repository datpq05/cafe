package com.artisan.cafe.service;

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

public interface CustomerAuthService {

    record PendingActivation(long id, String phone, String email, String code, String ip) {}

    CodeSentResponse register(CustomerRegisterRequest request);

    CodeSentResponse sendActivationCode(String phone, String email);

    CodeSentResponse verifyAtCounterAndSendActivation(String phone, String code);

    PendingActivation prepareActivationCode(String phone, String email);

    CodeSentResponse deliverActivationCode(PendingActivation pending);

    CustomerLoginResponse verifyRegistration(CustomerRegisterVerifyRequest request);

    CustomerLoginResponse activate(CustomerActivateRequest request);

    CustomerLoginResponse activateLink(CustomerActivateLinkRequest request);

    OtpSentResponse requestOtp(CustomerOtpRequest request);

    CustomerLoginResponse verifyOtp(CustomerOtpVerifyRequest request);

    CustomerLoginResponse login(CustomerLoginRequest request);

    void resetPassword(CustomerPasswordResetRequest request);
}

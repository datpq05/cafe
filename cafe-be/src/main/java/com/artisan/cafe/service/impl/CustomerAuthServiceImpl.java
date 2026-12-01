package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.JwtType;
import com.artisan.cafe.common.enums.LoginAttemptResult;
import com.artisan.cafe.common.enums.OtpPurpose;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.configuration.RequestIp;
import com.artisan.cafe.dto.request.CustomerLoginRequest;
import com.artisan.cafe.dto.request.CustomerOtpRequest;
import com.artisan.cafe.dto.request.CustomerOtpVerifyRequest;
import com.artisan.cafe.dto.request.CustomerPasswordResetRequest;
import com.artisan.cafe.dto.response.CustomerLoginResponse;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.OtpSentResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.mapper.CustomerMapper;
import com.artisan.cafe.model.Customer;
import com.artisan.cafe.repository.CustomerRepository;
import com.artisan.cafe.repository.OtpAttempts;
import com.artisan.cafe.service.CustomerAuthService;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class CustomerAuthServiceImpl implements CustomerAuthService {

    private static final int OTP_EXPIRES_SECONDS = 300;
    private static final int MAX_OTP_PER_10_MINUTES = 3;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CustomerRepository customers;
    private final OtpAttempts otpAttempts;
    private final CustomerMapper mapper;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final AppProperties props;
    private final Environment env;
    private final String dummyHash;

    public CustomerAuthServiceImpl(CustomerRepository customers, OtpAttempts otpAttempts,
                                   CustomerMapper mapper, PasswordEncoder encoder,
                                   JwtEncoder jwt, AppProperties props, Environment env) {
        this.customers = customers;
        this.otpAttempts = otpAttempts;
        this.mapper = mapper;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.env = env;
        this.dummyHash = encoder.encode("khong-co-khach-hang");
    }

    @Override
    @Transactional
    public OtpSentResponse requestOtp(CustomerOtpRequest request) {
        ensureOtpEnabled();
        String phone = normalizePhone(request.getPhone());
        if (otpAttempts.countRecentOtps(phone) >= MAX_OTP_PER_10_MINUTES) {
            throw new AppException(ErrorCode.OTP_RATE_LIMITED, "Bạn đã yêu cầu OTP quá số lần cho phép, hãy thử lại sau 10 phút");
        }
        OtpPurpose purpose = request.getPurpose() != null ? request.getPurpose() : OtpPurpose.LOGIN;
        String otp = "%06d".formatted(RANDOM.nextInt(1_000_000));
        otpAttempts.saveOtp(phone, encoder.encode(otp), purpose.name(),
                OffsetDateTime.now().plusSeconds(OTP_EXPIRES_SECONDS), RequestIp.current());
        if (env.acceptsProfiles(Profiles.of("dev"))) {
            log.info("OTP [{}] cho {}: {}", purpose.name(), phone, otp);
        }

        OtpSentResponse res = new OtpSentResponse();
        res.setSent(true);
        res.setExpiresInSeconds(OTP_EXPIRES_SECONDS);
        return res;
    }

    @Override
    @Transactional
    public CustomerLoginResponse verifyOtp(CustomerOtpVerifyRequest request) {
        ensureOtpEnabled();
        String phone = normalizePhone(request.getPhone());
        verifyAndConsumeOtp(phone, request.getOtp(), null);

        Customer customer = customers.findByPhone(phone).orElseGet(() -> {
            Customer created = new Customer();
            created.setPhone(phone);
            created.setFullName(request.getFullName() != null && !request.getFullName().isBlank()
                    ? request.getFullName().trim() : "Khách " + phone.substring(Math.max(0, phone.length() - 4)));
            created.setActive(true);
            return customers.saveAndFlush(created);
        });
        if (!customer.isActive()) {
            throw new LockedException("Tài khoản khách đang bị khóa");
        }
        return issueToken(customer);
    }

    @Override
    public CustomerLoginResponse login(CustomerLoginRequest request) {
        String phone = normalizePhone(request.getPhone());
        Customer customer = customers.findByPhone(phone).orElse(null);
        boolean canLogin = customer != null && customer.getPasswordHash() != null && customer.isActive();
        String hash = canLogin ? customer.getPasswordHash() : dummyHash;
        boolean matches = encoder.matches(request.getPassword(), hash);
        if (!canLogin) {
            if (customer != null && !customer.isActive()) {
                throw new LockedException("Tài khoản khách đang bị khóa");
            }
            throw new BadCredentialsException("Số điện thoại hoặc mật khẩu không đúng");
        }
        LoginAttemptResult result = otpAttempts.recordPasswordAttempt(customer.getId(), hash, matches);
        if (result == LoginAttemptResult.LOCKED) {
            throw new LockedException("Tài khoản đang bị khóa do nhập sai nhiều lần");
        }
        if (result != LoginAttemptResult.ACCEPTED) {
            throw new BadCredentialsException("Số điện thoại hoặc mật khẩu không đúng");
        }
        return issueToken(customer);
    }

    @Override
    @Transactional
    public void resetPassword(CustomerPasswordResetRequest request) {
        ensureOtpEnabled();
        String phone = normalizePhone(request.getPhone());
        verifyAndConsumeOtp(phone, request.getOtp(), OtpPurpose.RESET_PASSWORD.name());
        Customer customer = customers.findByPhone(phone)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ hoặc số điện thoại chưa đăng ký"));
        if (!customer.isActive()) {
            throw new LockedException("Tài khoản khách đang bị khóa");
        }
        customer.setPasswordHash(encoder.encode(request.getNewPassword()));
        customers.saveAndFlush(customer);
        otpAttempts.resetLock(customer.getId());
    }

    private void verifyAndConsumeOtp(String phone, String rawOtp, String purpose) {
        var rowOpt = otpAttempts.findLatestActiveOtp(phone, purpose);
        String hash = rowOpt.map(OtpAttempts.OtpRow::codeHash).orElse(dummyHash);
        boolean matches = encoder.matches(rawOtp, hash);
        if (rowOpt.isEmpty()) {
            throw new AppException(ErrorCode.OTP_INVALID, "Mã OTP không đúng hoặc đã hết hạn");
        }
        boolean consumed = otpAttempts.recordAttempt(rowOpt.get().id(), matches);
        if (!consumed) {
            throw new AppException(ErrorCode.OTP_INVALID, "Mã OTP không đúng hoặc đã vượt quá số lần thử");
        }
    }

    private CustomerLoginResponse issueToken(Customer customer) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(props.getJwt().getTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.getJwt().getIssuer())
                .subject(Long.toString(customer.getId()))
                .claim(JwtType.CLAIM, JwtType.CUSTOMER.name())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .build();
        String token = jwt.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        CustomerProfileResponse profile = mapper.toProfile(customer);
        otpAttempts.enrichProfileTier(profile);

        CustomerLoginResponse res = new CustomerLoginResponse();
        res.setAccessToken(token);
        res.setExpiresAt(expiresAt);
        res.setCustomer(profile);
        return res;
    }

    private void ensureOtpEnabled() {
        if (!env.acceptsProfiles(Profiles.of("dev"))) {
            throw new AppException(ErrorCode.CHANNEL_CLOSED, "Đăng nhập OTP chỉ mở ở profile dev khi chưa tích hợp SMS");
        }
    }

    private static String normalizePhone(String phone) {
        String p = phone == null ? "" : phone.trim();
        if (p.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Số điện thoại không được trống");
        }
        return p;
    }
}

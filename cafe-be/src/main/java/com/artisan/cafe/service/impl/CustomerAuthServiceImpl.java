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
import com.artisan.cafe.dto.request.CustomerRegisterRequest;
import com.artisan.cafe.dto.request.CustomerRegisterVerifyRequest;
import com.artisan.cafe.dto.request.CustomerActivateRequest;
import com.artisan.cafe.dto.request.CustomerActivateLinkRequest;
import com.artisan.cafe.dto.response.CodeSentResponse;
import com.artisan.cafe.dto.response.CustomerLoginResponse;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.OtpSentResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.mapper.CustomerMapper;
import com.artisan.cafe.model.Customer;
import com.artisan.cafe.repository.CustomerRepository;
import com.artisan.cafe.repository.CustomerSelfServiceAudit;
import com.artisan.cafe.repository.OtpAttempts;
import com.artisan.cafe.service.CustomerAuthService;
import com.artisan.cafe.service.CustomerMailSender;
import com.artisan.cafe.service.CustomerService;
import com.artisan.cafe.utils.CustomerEmailTemplates;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Base64;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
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
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Value;

@Slf4j
@Service
public class CustomerAuthServiceImpl implements CustomerAuthService {

    private static final int OTP_EXPIRES_SECONDS = 600;
    private static final int MAX_OTP_PER_10_MINUTES = 3;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CustomerRepository customers;
    private final CustomerSelfServiceAudit audit;
    private final OtpAttempts otpAttempts;
    private final CustomerMapper mapper;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final AppProperties props;
    private final Environment env;
    private final String dummyHash;
    private final CustomerMailSender mailSender;
    private final CustomerService customerService;
    private final TransactionTemplate transactions;
    @Value("${app.customer.fe-url:http://localhost:5173}")
    private String feUrl;
    @Value("${app.customer.otp-max-per-ip-hour:20}")
    private int otpMaxPerIpHour;

    public CustomerAuthServiceImpl(CustomerRepository customers, CustomerSelfServiceAudit audit, OtpAttempts otpAttempts,
                                   CustomerMapper mapper, PasswordEncoder encoder,
                                   JwtEncoder jwt, AppProperties props, Environment env,
                                   CustomerMailSender mailSender, CustomerService customerService,
                                   TransactionTemplate transactions) {
        this.customers = customers;
        this.audit = audit;
        this.otpAttempts = otpAttempts;
        this.mapper = mapper;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.env = env;
        this.mailSender = mailSender;
        this.customerService = customerService;
        this.transactions = transactions;
        this.dummyHash = encoder.encode("khong-co-khach-hang");
    }

    @Override
    public CodeSentResponse sendActivationCode(String phone, String email) {
        String normalized = normalizeEmail(email);
        PendingActivation pending = transactions.execute(status -> {
            Customer customer = customers.findByPhoneForUpdate(phone)
                    .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Không tìm thấy khách hàng"));
            if (customer.getEmail() == null || !normalized.equalsIgnoreCase(customer.getEmail())
                    || customer.getActivatedAt() != null || customer.getPasswordHash() != null
                    || customer.getEmailVerifiedAt() != null)
                throw new AppException(ErrorCode.CUSTOMER_ALREADY_REGISTERED, "Thông tin kích hoạt đã thay đổi");
            return prepareActivationCode(phone, normalized);
        });
        return deliverActivationCode(pending);
    }

    @Override
    public CodeSentResponse verifyAtCounterAndSendActivation(String phone, String code) {
        PendingActivation pending = transactions.execute(status -> {
            Customer customer = customers.findByPhoneForUpdate(normalizePhone(phone))
                    .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ"));
            if (customer.getPasswordHash() != null || customer.getEmailVerifiedAt() != null || !customer.isActive()) {
                throw new AppException(ErrorCode.CUSTOMER_ALREADY_REGISTERED, "Thông tin kích hoạt đã thay đổi");
            }
            var otp = otpAttempts.findLatestActiveOtp(customer.getPhone(), OtpPurpose.ACTIVATE.name())
                    .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ"));
            var details = otpAttempts.registrationDetails(otp.id()).orElseThrow(
                    () -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ"));
            if (customer.getEmail() == null || details.email() == null
                    || !customer.getEmail().equalsIgnoreCase(details.email())) {
                throw new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ");
            }
            consumeOtp(otp, code);
            byte[] random = new byte[32];
            RANDOM.nextBytes(random);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
            String ip = RequestIp.current();
            long id = createEmailOtp(customer.getPhone(), customer.getEmail(), OtpPurpose.ACTIVATE_LINK, null, null, token, ip);
            return new PendingActivation(id, customer.getPhone(), customer.getEmail(), token, ip);
        });
        deliverEmailOtp(pending.id(), pending.phone(), pending.email(), OtpPurpose.ACTIVATE_LINK, pending.code(), pending.ip());
        CodeSentResponse response = new CodeSentResponse();
        response.setSent(true);
        response.setExpiresInSeconds(OTP_EXPIRES_SECONDS);
        int at = pending.email().indexOf('@');
        response.setMaskedEmail(pending.email().substring(0, Math.min(2, at)) + "***" + pending.email().substring(at));
        return response;
    }

    @Override
    public PendingActivation prepareActivationCode(String phone, String email) {
        String normalized = normalizeEmail(email);
        Customer customer = customers.findByPhoneForUpdate(phone)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Không tìm thấy khách hàng"));
        if (customer.getEmail() == null || !normalized.equalsIgnoreCase(customer.getEmail())
                || customer.getActivatedAt() != null || customer.getPasswordHash() != null
                || customer.getEmailVerifiedAt() != null)
            throw new AppException(ErrorCode.CUSTOMER_ALREADY_REGISTERED, "Thông tin kích hoạt đã thay đổi");
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        String ip = RequestIp.current();
        long id = createEmailOtp(phone, normalized, OtpPurpose.ACTIVATE, null, null, code, ip);
        return new PendingActivation(id, phone, normalized, code, ip);
    }

    @Override
    public CodeSentResponse deliverActivationCode(PendingActivation pending) {
        deliverEmailOtp(pending.id(), pending.phone(), pending.email(), OtpPurpose.ACTIVATE, pending.code(), pending.ip());
        CodeSentResponse response = new CodeSentResponse();
        response.setSent(true);
        response.setExpiresInSeconds(OTP_EXPIRES_SECONDS);
        int at = pending.email().indexOf('@');
        response.setMaskedEmail(pending.email().substring(0, Math.min(2, at)) + "***" + pending.email().substring(at));
        return response;
    }

    @Override
    public CodeSentResponse register(CustomerRegisterRequest request) {
        String phone = normalizePhone(request.getPhone());
        String email = normalizeEmail(request.getEmail());
        checkRegistration(phone, email);
        sendEmailOtp(phone, email, OtpPurpose.REGISTER, request.getFullName().trim(),
                encoder.encode(request.getPassword()));
        CodeSentResponse response = new CodeSentResponse();
        response.setSent(true);
        response.setExpiresInSeconds(OTP_EXPIRES_SECONDS);
        int at = email.indexOf('@');
        response.setMaskedEmail(email.substring(0, Math.min(2, at)) + "***" + email.substring(at));
        return response;
    }

    @Override
    @Transactional
    public CustomerLoginResponse verifyRegistration(CustomerRegisterVerifyRequest request) {
        String phone = normalizePhone(request.getPhone());
        String email = normalizeEmail(request.getEmail());
        customers.findByPhoneForUpdate(phone);
        checkRegistration(phone, email);
        var otp = otpAttempts.findLatestActiveOtp(phone, OtpPurpose.REGISTER.name())
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không đúng hoặc đã hết hạn"));
        var details = otpAttempts.registrationDetails(otp.id())
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ"));
        if (details.email() == null || !email.equalsIgnoreCase(details.email()) || details.passwordHash() == null) {
            otpAttempts.recordAttempt(otp.id(), false);
            throw new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ");
        }
        consumeOtp(otp, request.getCode());
        Customer customer = customers.findByPhone(phone).orElseGet(Customer::new);
        if (!customer.isActive()) throw new LockedException("Tài khoản khách đang bị khóa");
        customer.setPhone(phone);
        if (customer.getId() == null) customer.setFullName(details.name());
        customer.setEmail(email);
        customer.setPasswordHash(details.passwordHash());
        customer.setPasswordChangedAt(OffsetDateTime.now());
        customer.setEmailVerifiedAt(OffsetDateTime.now());
        customer.setActivatedAt(OffsetDateTime.now());
        try {
            customers.saveAndFlush(customer);
            audit.log(customer.getId(), "CUSTOMER_SELF_REGISTERED", RequestIp.current());
            customerService.claimPendingOrdersByPhone(customer.getId(), customer.getPhone());
            return issueToken(customer);
        } catch (DataIntegrityViolationException ex) {
            String message = ex.getMostSpecificCause().getMessage();
            if (message != null && message.contains("customers_email_key"))
                throw new AppException(ErrorCode.EMAIL_IN_USE, "Email đã được sử dụng");
            if (message != null && message.contains("customers_phone_key"))
                throw new AppException(ErrorCode.CUSTOMER_ALREADY_REGISTERED, "Số điện thoại đã có tài khoản");
            throw ex;
        }
    }

    @Override
    @Transactional
    public CustomerLoginResponse activate(CustomerActivateRequest request) {
        String phone = normalizePhone(request.getPhone());
        Customer customer = customers.findByPhoneForUpdate(phone)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ"));
        if (customer.getPasswordHash() != null || customer.getEmailVerifiedAt() != null)
            throw new AppException(ErrorCode.CUSTOMER_ALREADY_REGISTERED, "Số điện thoại đã có tài khoản");
        if (!customer.isActive()) throw new LockedException("Tài khoản khách đang bị khóa");
        var otp = otpAttempts.findLatestActiveOtp(phone, OtpPurpose.ACTIVATE.name())
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ"));
        var details = otpAttempts.registrationDetails(otp.id()).orElseThrow();
        if (customer.getEmail() == null || details.email() == null || !customer.getEmail().equalsIgnoreCase(details.email()))
            throw new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ");
        consumeOtp(otp, request.getCode());
        customer.setPasswordHash(encoder.encode(request.getPassword()));
        customer.setPasswordChangedAt(OffsetDateTime.now());
        customer.setActivatedAt(OffsetDateTime.now());
        customer.setEmailVerifiedAt(OffsetDateTime.now());
        customers.saveAndFlush(customer);
        audit.log(customer.getId(), "CUSTOMER_ACTIVATED", RequestIp.current());
        customerService.claimPendingOrdersByPhone(customer.getId(), customer.getPhone());
        return issueToken(customer);
    }

    @Override
    @Transactional
    public CustomerLoginResponse activateLink(CustomerActivateLinkRequest request) {
        String phone = normalizePhone(request.getPhone());
        Customer customer = customers.findByPhoneForUpdate(phone)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Liên kết không hợp lệ hoặc đã hết hạn"));
        if (customer.getPasswordHash() != null || customer.getEmailVerifiedAt() != null)
            throw new AppException(ErrorCode.CUSTOMER_ALREADY_REGISTERED, "Số điện thoại đã có tài khoản");
        if (!customer.isActive()) throw new LockedException("Tài khoản khách đang bị khóa");
        var otp = otpAttempts.findLatestActiveOtp(phone, OtpPurpose.ACTIVATE_LINK.name())
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Liên kết không hợp lệ hoặc đã hết hạn"));
        var details = otpAttempts.registrationDetails(otp.id())
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Liên kết không hợp lệ hoặc đã hết hạn"));
        if (customer.getEmail() == null || details.email() == null || !customer.getEmail().equalsIgnoreCase(details.email()))
            throw new AppException(ErrorCode.OTP_INVALID, "Liên kết không hợp lệ hoặc đã hết hạn");
        consumeOtp(otp, request.getToken());
        customer.setPasswordHash(encoder.encode(request.getPassword()));
        customer.setPasswordChangedAt(OffsetDateTime.now());
        customer.setActivatedAt(OffsetDateTime.now());
        customer.setEmailVerifiedAt(OffsetDateTime.now());
        customers.saveAndFlush(customer);
        audit.log(customer.getId(), "CUSTOMER_ACTIVATED", RequestIp.current());
        customerService.claimPendingOrdersByPhone(customer.getId(), customer.getPhone());
        return issueToken(customer);
    }

    private void checkRegistration(String phone, String email) {
        Customer existing = customers.findByPhone(phone).orElse(null);
        if (existing != null) {
            if (existing.getPasswordHash() != null || existing.getEmailVerifiedAt() != null || existing.getActivatedAt() != null)
                throw new AppException(ErrorCode.CUSTOMER_ALREADY_REGISTERED, "Số điện thoại đã có tài khoản, hãy đăng nhập hoặc dùng Quên mật khẩu");
                if (existing.getEmail() == null || existing.getEmail().isBlank())
                    throw new AppException(ErrorCode.CUSTOMER_NEEDS_COUNTER, "Nhờ quầy thêm email cho số điện thoại này để kích hoạt");
                if (!existing.getEmail().equalsIgnoreCase(email))
                    throw new AppException(ErrorCode.CUSTOMER_EMAIL_MISMATCH, "Vui lòng dùng email đã đăng ký tại quầy hoặc nhờ quầy cập nhật");
        }
        customers.findByEmailIgnoreCase(email).ifPresent(other -> {
            if (existing == null || !other.getId().equals(existing.getId()))
                throw new AppException(ErrorCode.EMAIL_IN_USE, "Email đã được sử dụng");
        });
    }

    private void sendEmailOtp(String phone, String email, OtpPurpose purpose, String name, String passwordHash) {
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        String ip = RequestIp.current();
        Long id = transactions.execute(status -> createEmailOtp(phone, email, purpose, name, passwordHash, code, ip));
        deliverEmailOtp(id, phone, email, purpose, code, ip);
    }

    private long createEmailOtp(String phone, String email, OtpPurpose purpose, String name, String passwordHash,
                                String code, String ip) {
        String hash = encoder.encode(code);
        otpAttempts.lockEmailOtpLimits(phone, email, ip);
        if (otpAttempts.countRecentOtps(phone) >= 5 || otpAttempts.countRecentOtpsForEmail(email) >= 5
                || otpAttempts.countRecentOtpsForIp(ip) >= otpMaxPerIpHour)
            throw new AppException(ErrorCode.OTP_RATE_LIMITED, "Bạn đã yêu cầu mã quá số lần cho phép, hãy thử lại sau 10 phút");
        return otpAttempts.saveEmailOtp(phone, email, "PENDING:" + hash, purpose.name(),
                OffsetDateTime.now().plusSeconds(OTP_EXPIRES_SECONDS), ip, name, passwordHash);
    }

    private void deliverEmailOtp(long id, String phone, String email, OtpPurpose purpose, String code, String ip) {
        try {
            mailSender.send(email, CustomerEmailTemplates.subject(purpose.name()),
                    CustomerEmailTemplates.text(purpose.name(), code, phone, feUrl),
                    CustomerEmailTemplates.html(purpose.name(), code, phone, feUrl));
        } catch (RuntimeException ex) {
            transactions.executeWithoutResult(status -> otpAttempts.invalidateOtp(id));
            throw new AppException(ErrorCode.EMAIL_SEND_FAILED, "Chưa gửi được email, thử lại sau");
        }
        transactions.executeWithoutResult(status -> {
            if (purpose == OtpPurpose.ACTIVATE || purpose == OtpPurpose.ACTIVATE_LINK) {
                Customer customer = customers.findByPhoneForUpdate(phone).orElse(null);
                if (customer == null || customer.getEmail() == null || !email.equalsIgnoreCase(customer.getEmail())
                        || customer.getActivatedAt() != null || customer.getPasswordHash() != null
                        || customer.getEmailVerifiedAt() != null) {
                    otpAttempts.invalidateOtp(id);
                    return;
                }
            }
            otpAttempts.lockEmailOtpLimits(phone, email, ip);
            otpAttempts.publishEmailOtp(id, phone, purpose.name());
        });
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public OtpSentResponse requestOtp(CustomerOtpRequest request) {
        String phone = normalizePhone(request.getPhone());
        OtpPurpose purpose = request.getPurpose() != null ? request.getPurpose() : OtpPurpose.LOGIN;
        if (purpose == OtpPurpose.RESET_PASSWORD) {
            try {
                customers.findByPhone(phone).filter(c -> c.getEmail() != null && c.getEmailVerifiedAt() != null && c.isActive())
                        .ifPresent(c -> sendEmailOtp(phone, normalizeEmail(c.getEmail()), purpose, null, null));
            } catch (RuntimeException ex) {
                log.warn("Không thể gửi mã đặt lại mật khẩu: {}", ex.getClass().getSimpleName());
            }
            OtpSentResponse response = new OtpSentResponse();
            response.setSent(true);
            response.setExpiresInSeconds(OTP_EXPIRES_SECONDS);
            return response;
        }
        if (purpose != OtpPurpose.LOGIN) throw new AppException(ErrorCode.INVALID_INPUT, "Mục đích OTP không hợp lệ");
        ensureOtpEnabled();
        if (otpAttempts.countRecentOtps(phone) >= MAX_OTP_PER_10_MINUTES) {
            throw new AppException(ErrorCode.OTP_RATE_LIMITED, "Bạn đã yêu cầu OTP quá số lần cho phép, hãy thử lại sau 10 phút");
        }
        String otp = "%06d".formatted(RANDOM.nextInt(1_000_000));
        otpAttempts.saveOtp(phone, encoder.encode(otp), purpose.name(),
                OffsetDateTime.now().plusSeconds(OTP_EXPIRES_SECONDS), RequestIp.current(), otpMaxPerIpHour);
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
        verifyAndConsumeOtp(phone, request.getOtp(), OtpPurpose.LOGIN.name());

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
        customerService.claimPendingOrdersByPhone(customer.getId(), customer.getPhone());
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
        customerService.claimPendingOrdersByPhone(customer.getId(), customer.getPhone());
        return issueToken(customer);
    }

    @Override
    @Transactional
    public void resetPassword(CustomerPasswordResetRequest request) {
        String phone = normalizePhone(request.getPhone());
        Customer customer = customers.findByPhone(phone)
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ hoặc số điện thoại chưa đăng ký"));
        if (!customer.isActive()) {
            throw new LockedException("Tài khoản khách đang bị khóa");
        }
        var otp = otpAttempts.findLatestActiveOtp(phone, OtpPurpose.RESET_PASSWORD.name())
                .orElseThrow(() -> new AppException(ErrorCode.OTP_INVALID, "Mã OTP không đúng hoặc đã hết hạn"));
        var details = otpAttempts.registrationDetails(otp.id()).orElseThrow();
        if (customer.getEmailVerifiedAt() == null || customer.getEmail() == null || details.email() == null
                || !customer.getEmail().equalsIgnoreCase(details.email())) {
            throw new AppException(ErrorCode.OTP_INVALID, "Mã OTP không hợp lệ");
        }
        consumeOtp(otp, request.getOtp());
        customer.setPasswordHash(encoder.encode(request.getNewPassword()));
        customer.setPasswordChangedAt(OffsetDateTime.now());
        customers.saveAndFlush(customer);
        otpAttempts.resetLock(customer.getId());
        audit.log(customer.getId(), "CUSTOMER_PASSWORD_RESET", RequestIp.current());
    }

    private void verifyAndConsumeOtp(String phone, String rawOtp, String purpose) {
        var rowOpt = otpAttempts.findLatestActiveOtp(phone, purpose);
        String hash = rowOpt.map(OtpAttempts.OtpRow::codeHash).orElse(dummyHash);
        boolean matches = encoder.matches(rawOtp, hash);
        if (rowOpt.isEmpty()) {
            throw new AppException(ErrorCode.OTP_INVALID, "Mã OTP không đúng hoặc đã hết hạn");
        }
        boolean consumed = matches ? otpAttempts.consumeOtp(rowOpt.get().id()) : otpAttempts.recordAttempt(rowOpt.get().id(), false);
        if (!consumed) {
            throw new AppException(ErrorCode.OTP_INVALID, "Mã OTP không đúng hoặc đã vượt quá số lần thử");
        }
    }

    private void consumeOtp(OtpAttempts.OtpRow otp, String rawOtp) {
        boolean matches = encoder.matches(rawOtp, otp.codeHash());
        if (!(matches ? otpAttempts.consumeOtp(otp.id()) : otpAttempts.recordAttempt(otp.id(), false))) {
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

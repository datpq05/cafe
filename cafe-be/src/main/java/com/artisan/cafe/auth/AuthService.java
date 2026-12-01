package com.artisan.cafe.auth;

import com.artisan.cafe.auth.dto.EmployeeResponse;
import com.artisan.cafe.auth.dto.LoginRequest;
import com.artisan.cafe.auth.dto.LoginResponse;
import com.artisan.cafe.common.config.AppProperties;
import com.artisan.cafe.common.error.NotFoundException;
import com.artisan.cafe.common.security.JwtType;
import com.artisan.cafe.common.security.PermissionReader;
import java.time.Instant;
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

@Service
public class AuthService {

    private final EmployeeRepository employees;
    private final LoginAttempts loginAttempts;
    private final EmployeeMapper mapper;
    private final PermissionReader permissions;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final AppProperties props;
    private final String dummyHash;

    public AuthService(EmployeeRepository employees, LoginAttempts loginAttempts, EmployeeMapper mapper,
                       PermissionReader permissions, PasswordEncoder encoder, JwtEncoder jwt, AppProperties props) {
        this.employees = employees;
        this.loginAttempts = loginAttempts;
        this.mapper = mapper;
        this.permissions = permissions;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.dummyHash = encoder.encode("khong-co-tai-khoan");
    }

    public LoginResponse login(LoginRequest request) {
        String username = request.getUsername();
        Employee e = employees.findByUsername(username).orElse(null);
        boolean canLogin = e != null && e.getPasswordHash() != null && "ACTIVE".equals(e.getStatus());
        // Mỗi lần thử đều chạy BCrypt, kể cả khi tên không tồn tại hoặc đang khóa.
        String hash = canLogin ? e.getPasswordHash() : dummyHash;
        boolean matches = encoder.matches(request.getPassword(), hash);
        LoginAttempts.Result attempt = canLogin
                ? loginAttempts.record(e.getId(), hash, matches) : loginAttempts.recordUnknown(username);
        if (attempt == LoginAttempts.Result.LOCKED) {
            throw new LockedException("Tài khoản đang bị khóa. Vui lòng thử lại sau");
        }
        if (attempt != LoginAttempts.Result.ACCEPTED) {
            throw new BadCredentialsException("Tên đăng nhập hoặc mật khẩu không đúng");
        }
        Instant now = Instant.now();
        Instant expiresAt = now.plus(props.getJwt().getTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(props.getJwt().getIssuer())
                .subject(e.getId().toString()).claim(JwtType.CLAIM, JwtType.STAFF.name())
                .issuedAt(now).expiresAt(expiresAt).build();
        LoginResponse response = new LoginResponse();
        response.setAccessToken(jwt.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue());
        response.setExpiresAt(expiresAt);
        response.setEmployee(mapper.toResponse(e, permissions.permissions(e.getId())));
        return response;
    }

    @Transactional(readOnly = true)
    public EmployeeResponse me(long id) {
        Employee e = employees.findById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));
        return mapper.toResponse(e, permissions.permissions(id));
    }
}

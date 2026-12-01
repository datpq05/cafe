package com.artisan.cafe.auth;

import com.artisan.cafe.auth.dto.EmployeeResponse;
import com.artisan.cafe.auth.dto.LoginRequest;
import com.artisan.cafe.auth.dto.LoginResponse;
import com.artisan.cafe.common.config.AppProperties;
import com.artisan.cafe.common.error.NotFoundException;
import com.artisan.cafe.common.security.PermissionReader;
import java.time.Instant;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final EmployeeRepository employees;
    private final EmployeeMapper mapper;
    private final PermissionReader permissions;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final AppProperties props;
    private final String dummyHash;

    public AuthService(EmployeeRepository employees, EmployeeMapper mapper, PermissionReader permissions,
                       PasswordEncoder encoder, JwtEncoder jwt, AppProperties props) {
        this.employees = employees;
        this.mapper = mapper;
        this.permissions = permissions;
        this.encoder = encoder;
        this.jwt = jwt;
        this.props = props;
        this.dummyHash = encoder.encode("khong-co-tai-khoan");
    }

    public LoginResponse login(LoginRequest request) {
        Employee e = employees.findByUsername(request.getUsername()).orElse(null);
        // Luôn so bản băm để thời gian trả lời không cho biết tài khoản có tồn tại hay không.
        String hash = e == null || e.getPasswordHash() == null ? dummyHash : e.getPasswordHash();
        boolean matches = encoder.matches(request.getPassword(), hash);
        if (!matches || e == null || e.getPasswordHash() == null || !"ACTIVE".equals(e.getStatus())) {
            throw new BadCredentialsException("Tên đăng nhập hoặc mật khẩu không đúng");
        }
        Instant now = Instant.now();
        Instant expiresAt = now.plus(props.getJwt().getTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(props.getJwt().getIssuer())
                .subject(e.getId().toString()).issuedAt(now).expiresAt(expiresAt).build();
        LoginResponse response = new LoginResponse();
        response.setAccessToken(jwt.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue());
        response.setExpiresAt(expiresAt);
        response.setEmployee(mapper.toResponse(e, permissions.permissions(e.getId())));
        return response;
    }

    public EmployeeResponse me(long id) {
        Employee e = employees.findById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));
        return mapper.toResponse(e, permissions.permissions(id));
    }
}

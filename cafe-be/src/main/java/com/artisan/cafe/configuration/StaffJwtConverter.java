package com.artisan.cafe.configuration;

import com.artisan.cafe.common.enums.JwtType;
import com.artisan.cafe.repository.PermissionReader;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StaffJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final PermissionReader permissions;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        // Chỉ xác thực nhân viên ở đây; luồng OTP cho khách sẽ dùng bộ chuyển đổi riêng.
        if (!JwtType.STAFF.name().equals(jwt.getClaims().get(JwtType.CLAIM))) {
            throw new InvalidBearerTokenException("Phiên không hợp lệ");
        }
        long id;
        try {
            id = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new InvalidBearerTokenException("Phiên không hợp lệ");
        }
        if (!permissions.isActive(id)) {
            throw new InvalidBearerTokenException("Tài khoản không còn hoạt động");
        }
        return new StaffAuthentication(id,
                AuthorityUtils.createAuthorityList(permissions.permissions(id).toArray(String[]::new)));
    }
}

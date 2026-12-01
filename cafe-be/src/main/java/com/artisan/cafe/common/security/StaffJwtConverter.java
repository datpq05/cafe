package com.artisan.cafe.common.security;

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

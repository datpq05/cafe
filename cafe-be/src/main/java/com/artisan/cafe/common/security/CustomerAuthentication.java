package com.artisan.cafe.common.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/** Danh tính khách, không mang quyền của nhân viên. */
public class CustomerAuthentication extends AbstractAuthenticationToken {

    private final long customerId;

    public CustomerAuthentication(long customerId) {
        super(List.of());
        this.customerId = customerId;
        setAuthenticated(true);
    }

    public long getCustomerId() {
        return customerId;
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public Object getPrincipal() {
        return customerId;
    }

    @Override
    public String getName() {
        return "customer:" + customerId;
    }
}

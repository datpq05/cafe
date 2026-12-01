package com.artisan.cafe.common.security;

import java.util.Collection;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

/** Nhân viên đang thao tác. Quyền được đọc lại từ database ở mỗi yêu cầu. */
public class StaffAuthentication extends AbstractAuthenticationToken {

    private final long employeeId;

    public StaffAuthentication(long employeeId, Collection<? extends GrantedAuthority> authorities) {
        super(authorities);
        this.employeeId = employeeId;
        setAuthenticated(true);
    }

    public long getEmployeeId() {
        return employeeId;
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public Object getPrincipal() {
        return employeeId;
    }

    @Override
    public String getName() {
        return Long.toString(employeeId);
    }
}

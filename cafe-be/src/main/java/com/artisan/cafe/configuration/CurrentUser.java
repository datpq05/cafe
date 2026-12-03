package com.artisan.cafe.configuration;

import java.util.Optional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {

    private CurrentUser() {
    }

    public static Optional<Long> employeeId() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof StaffAuthentication staff
                ? Optional.of(staff.getEmployeeId())
                : Optional.empty();
    }

    public static long staffId() {
        return employeeId().orElseThrow(() -> new AccessDeniedException("Chỉ dành cho nhân viên"));
    }

    /** Quyền trực tiếp của nhân viên đang đăng nhập; không chấp nhận quyền chỉ được duyệt bằng PIN. */
    public static long requirePermission(String permission) {
        long id = staffId();
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean permitted = authentication.getAuthorities().stream()
                .anyMatch(authority -> permission.equals(authority.getAuthority()));
        if (!permitted) {
            throw new AccessDeniedException("Không có quyền " + permission);
        }
        return id;
    }

    public static Optional<Long> customerId() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof CustomerAuthentication customer
                ? Optional.of(customer.getCustomerId())
                : Optional.empty();
    }

    public static long customerIdRequired() {
        return customerId().orElseThrow(() -> new AccessDeniedException("Chỉ dành cho khách hàng"));
    }
}

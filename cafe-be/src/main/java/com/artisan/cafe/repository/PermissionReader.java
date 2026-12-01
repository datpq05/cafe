package com.artisan.cafe.repository;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PermissionReader {

    private final JdbcClient jdbc;

    public boolean isActive(long employeeId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM employees WHERE id = ? AND status = 'ACTIVE')")
                .param(employeeId).query(Boolean.class).single();
    }

    public boolean mustChangePassword(long employeeId) {
        return jdbc.sql("SELECT COALESCE((SELECT must_change_password FROM employees WHERE id = ?), false)")
                .param(employeeId).query(Boolean.class).single();
    }

    public boolean isCustomerActive(long customerId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM customers WHERE id = ? AND is_active)")
                .param(customerId).query(Boolean.class).single();
    }

    /** Quyền làm trực tiếp, không gồm quyền cần PIN của quản lý. */
    public List<String> permissions(long employeeId) {
        return jdbc.sql("""
                        SELECT DISTINCT rp.permission_code
                        FROM employee_roles er JOIN role_permissions rp ON rp.role_id = er.role_id
                        WHERE er.employee_id = ? AND NOT rp.requires_pin
                        ORDER BY 1""")
                .param(employeeId).query(String.class).list();
    }
}

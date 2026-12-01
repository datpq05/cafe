package com.artisan.cafe.repository;

import com.artisan.cafe.dto.response.PermissionResponse;
import com.artisan.cafe.dto.response.RolePermissionResponse;
import com.artisan.cafe.dto.response.RoleSummaryResponse;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class HrAdminReader {

    private final JdbcClient jdbc;

    public List<PermissionResponse> allPermissions() {
        return jdbc.sql("SELECT code, name FROM permissions ORDER BY code")
                .query((rs, i) -> {
                    PermissionResponse p = new PermissionResponse();
                    p.setCode(rs.getString("code"));
                    p.setName(rs.getString("name"));
                    return p;
                }).list();
    }

    public List<RolePermissionResponse> permissionsForRole(long roleId) {
        return jdbc.sql("""
                        SELECT rp.permission_code, p.name, rp.requires_pin
                        FROM role_permissions rp
                        JOIN permissions p ON p.code = rp.permission_code
                        WHERE rp.role_id = :roleId
                        ORDER BY rp.permission_code""")
                .param("roleId", roleId)
                .query((rs, i) -> {
                    RolePermissionResponse r = new RolePermissionResponse();
                    r.setPermissionCode(rs.getString("permission_code"));
                    r.setPermissionName(rs.getString("name"));
                    r.setRequiresPin(rs.getBoolean("requires_pin"));
                    return r;
                }).list();
    }

    public Map<Long, List<RoleSummaryResponse>> rolesByEmployeeIds(List<Long> employeeIds) {
        Map<Long, List<RoleSummaryResponse>> map = new HashMap<>();
        if (employeeIds.isEmpty()) {
            return map;
        }
        jdbc.sql("""
                        SELECT er.employee_id, r.id, r.code, r.name
                        FROM employee_roles er
                        JOIN roles r ON r.id = er.role_id
                        WHERE er.employee_id = ANY(:ids)
                        ORDER BY r.id""")
                .param("ids", employeeIds.toArray(Long[]::new))
                .query((rs, i) -> {
                    long empId = rs.getLong("employee_id");
                    RoleSummaryResponse summary = new RoleSummaryResponse();
                    summary.setId(rs.getLong("id"));
                    summary.setCode(rs.getString("code"));
                    summary.setName(rs.getString("name"));
                    map.computeIfAbsent(empId, k -> new java.util.ArrayList<>()).add(summary);
                    return summary;
                }).list();
        return map;
    }

    public void replaceEmployeeRoles(long employeeId, List<Long> roleIds) {
        jdbc.sql("DELETE FROM employee_roles WHERE employee_id = :empId")
                .param("empId", employeeId).update();
        for (Long roleId : roleIds) {
            jdbc.sql("INSERT INTO employee_roles (employee_id, role_id) VALUES (:empId, :roleId)")
                    .param("empId", employeeId).param("roleId", roleId).update();
        }
    }

    public void replaceRolePermissions(long roleId, List<Map.Entry<String, Boolean>> perms) {
        jdbc.sql("DELETE FROM role_permissions WHERE role_id = :roleId")
                .param("roleId", roleId).update();
        for (Map.Entry<String, Boolean> entry : perms) {
            jdbc.sql("INSERT INTO role_permissions (role_id, permission_code, requires_pin) VALUES (:roleId, :code, :pin)")
                    .param("roleId", roleId)
                    .param("code", entry.getKey())
                    .param("pin", entry.getValue())
                    .update();
        }
    }

    /** Đếm nhân viên ACTIVE còn quyền USER_MANAGE trực tiếp nếu loại trừ 1 nhân viên. */
    public long countOtherActiveAdmins(long excludedEmployeeId) {
        return jdbc.sql("""
                        SELECT count(DISTINCT e.id)
                        FROM employees e
                        JOIN employee_roles er ON er.employee_id = e.id
                        JOIN role_permissions rp ON rp.role_id = er.role_id
                        WHERE e.id <> :empId
                          AND e.status = 'ACTIVE'
                          AND rp.permission_code = 'USER_MANAGE'
                          AND NOT rp.requires_pin""")
                .param("empId", excludedEmployeeId).query(Long.class).single();
    }

    /** Đếm nhân viên ACTIVE còn quyền USER_MANAGE trực tiếp qua vai trò khác vai trò đang sửa. */
    public long countActiveAdminsWithoutRole(long excludedRoleId) {
        return jdbc.sql("""
                        SELECT count(DISTINCT e.id)
                        FROM employees e
                        JOIN employee_roles er ON er.employee_id = e.id
                        JOIN role_permissions rp ON rp.role_id = er.role_id
                        WHERE e.status = 'ACTIVE'
                          AND er.role_id <> :roleId
                          AND rp.permission_code = 'USER_MANAGE'
                          AND NOT rp.requires_pin""")
                .param("roleId", excludedRoleId).query(Long.class).single();
    }

    public boolean roleGrantsDirectAdmin(long roleId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM role_permissions
                            WHERE role_id = :roleId AND permission_code = 'USER_MANAGE' AND NOT requires_pin
                        )""")
                .param("roleId", roleId).query(Boolean.class).single();
    }

    public boolean rolesGrantDirectAdmin(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return false;
        }
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM role_permissions
                            WHERE role_id = ANY(:roleIds) AND permission_code = 'USER_MANAGE' AND NOT requires_pin
                        )""")
                .param("roleIds", roleIds.toArray(Long[]::new)).query(Boolean.class).single();
    }

    public int cancelFutureShifts(long employeeId) {
        return jdbc.sql("""
                        UPDATE shift_assignments sa
                        SET status = 'CANCELLED'
                        WHERE sa.employee_id = :empId
                          AND sa.status <> 'CANCELLED'
                          AND sa.starts_at > now()
                          AND NOT EXISTS (SELECT 1 FROM attendances a WHERE a.assignment_id = sa.id)""")
                .param("empId", employeeId).update();
    }

    public LocalDate todayBusinessDate() {
        return jdbc.sql("SELECT business_date()").query(LocalDate.class).single();
    }
}

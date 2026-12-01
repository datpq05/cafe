package com.artisan.cafe;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmployeeTests extends IntegrationTestBase {

    @Test
    void taoNhanVienBatDoiMatKhauDatPinVaChoNghi() throws Exception {
        String chu = token("chu");
        long cashierRoleId = Long.parseLong(ownerValue("SELECT id FROM roles WHERE code = 'CASHIER'"));
        long templateId = Long.parseLong(ownerValue("SELECT id FROM shift_templates WHERE code = 'S'"));

        // 1. Chủ quán tạo thu ngân mới -> nhận mật khẩu tạm một lần
        String createBody = mvc.perform(post("/api/admin/employees")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "HR01",
                                  "fullName": "Nguyễn Văn Thu Ngân",
                                  "phone": "0909000101",
                                  "email": "hr01@artisan.local",
                                  "position": "Thu ngân",
                                  "employmentType": "FULL_TIME",
                                  "hasInsurance": true,
                                  "hiredOn": "2026-01-01",
                                  "username": "hr01",
                                  "roleIds": [%d]
                                }
                                """.formatted(cashierRoleId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn().getResponse().getContentAsString();
        JsonNode created = json.readTree(createBody);
        long empId = created.get("id").asLong();
        String tempPassword = created.get("temporaryPassword").asString();
        assertThat(tempPassword).isNotBlank();

        // Xếp ca tương lai để kiểm tra cho nghỉ việc sẽ hủy ca chưa tới
        owner("""
                INSERT INTO shift_assignments (employee_id, template_id, work_date, starts_at, ends_at, status)
                VALUES (%d, %d, CURRENT_DATE + 5, now() + interval '5 days', now() + interval '5 days 8 hours', 'PUBLISHED')
                """.formatted(empId, templateId));

        // 2. Đăng nhập bằng mật khẩu tạm -> bị chặn cho tới khi đổi mật khẩu
        String loginRes = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("hr01", tempPassword)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.mustChangePassword").value(true))
                .andReturn().getResponse().getContentAsString();
        String empToken = "Bearer " + json.readTree(loginRes).get("accessToken").asString();

        // GET /api/auth/me vẫn đọc được để FE biết mustChangePassword
        mvc.perform(get("/api/auth/me").header("Authorization", empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));

        // Các API khác bị 403 PASSWORD_CHANGE_REQUIRED
        mvc.perform(get("/api/me/schedule?week=2026-12-07").header("Authorization", empToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        // Đổi mật khẩu ngắn < 8 ký tự bị từ chối
        mvc.perform(put("/api/me/password")
                        .header("Authorization", empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "%s", "newPassword": "short"}
                                """.formatted(tempPassword)))
                .andExpect(status().isBadRequest());

        // Đổi mật khẩu hợp lệ (>= 8 ký tự)
        mvc.perform(put("/api/me/password")
                        .header("Authorization", empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "%s", "newPassword": "mat-khau-moi-123"}
                                """.formatted(tempPassword)))
                .andExpect(status().isOk());

        // Sau khi đổi mật khẩu thì hết bị chặn PASSWORD_CHANGE_REQUIRED
        mvc.perform(get("/api/me/schedule?week=2026-12-07").header("Authorization", empToken))
                .andExpect(status().isOk());

        // 3. Đặt PIN theo FR-001: từ chối lặp số hoặc 1234, chấp nhận PIN hợp lệ
        mvc.perform(put("/api/me/pin")
                        .header("Authorization", empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pin": "1111"}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/me/pin")
                        .header("Authorization", empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pin": "1234"}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/me/pin")
                        .header("Authorization", empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pin": "4829"}
                                """))
                .andExpect(status().isOk());

        // 4. Cho nghỉ việc -> token cũ trả 401 và ca tương lai bị hủy
        mvc.perform(post("/api/admin/employees/" + empId + "/terminate")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TERMINATED"));

        mvc.perform(get("/api/auth/me").header("Authorization", empToken))
                .andExpect(status().isUnauthorized());
        assertThat(ownerValue("SELECT count(*) FROM shift_assignments WHERE employee_id = " + empId + " AND status = 'CANCELLED'"))
                .isEqualTo("1");
    }

    @Test
    void chanMatQuanTriCuoiVaCapNhatPhanQuyenMucLuong() throws Exception {
        String chu = token("chu");
        String quanLy = token("quanly");

        long t1Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        long ownerRoleId = Long.parseLong(ownerValue("SELECT id FROM roles WHERE code = 'OWNER'"));
        long cashierRoleId = Long.parseLong(ownerValue("SELECT id FROM roles WHERE code = 'CASHIER'"));

        // 1. Nhân viên cuối cùng có USER_MANAGE: không cho nghỉ, không bỏ quyền
        mvc.perform(post("/api/admin/employees/" + t1Id + "/terminate")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));

        mvc.perform(put("/api/admin/employees/" + t1Id)
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Chủ",
                                  "position": "Chủ quán",
                                  "employmentType": "FULL_TIME",
                                  "hasInsurance": false,
                                  "roleIds": [%d]
                                }
                                """.formatted(cashierRoleId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));

        mvc.perform(put("/api/admin/roles/" + ownerRoleId)
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Chủ quán",
                                  "permissions": [{"permissionCode": "PAYROLL_VIEW", "requiresPin": false}]
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));

        // 2. Tạo vai trò mới và đổi quyền -> có hiệu lực ngay + có nhật ký
        String roleRes = mvc.perform(post("/api/admin/roles")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "LEAD_BARISTA",
                                  "name": "Pha chế trưởng",
                                  "permissions": [{"permissionCode": "KITCHEN_UPDATE", "requiresPin": false}]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long roleId = json.readTree(roleRes).get("id").asLong();

        mvc.perform(put("/api/admin/roles/" + roleId)
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Pha chế ca trưởng",
                                  "permissions": [
                                    {"permissionCode": "KITCHEN_UPDATE", "requiresPin": false},
                                    {"permissionCode": "STOCK_MANAGE", "requiresPin": false}
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions.length()").value(2));

        // 3. Quản lý không xem được mức lương người khác (403)
        long t3Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T3'"));
        mvc.perform(get("/api/admin/employees/" + t3Id + "/compensations")
                        .header("Authorization", quanLy))
                .andExpect(status().isForbidden());

        // 4. Chủ quán tạo mức lương mới từ ngày X -> mức cũ kết thúc ngày X-1
        mvc.perform(post("/api/admin/employees/" + t3Id + "/compensations")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"validFrom": "2026-01-01", "payType": "HOURLY", "amount": 26000, "allowance": 200000}
                                """))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/admin/employees/" + t3Id + "/compensations")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"validFrom": "2026-06-01", "payType": "HOURLY", "amount": 30000, "allowance": 300000}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(30000));

        assertThat(ownerValue("""
                SELECT valid_to::text FROM compensations WHERE employee_id = %d AND valid_from = '2026-01-01'
                """.formatted(t3Id))).isEqualTo("2026-05-31");
    }
}

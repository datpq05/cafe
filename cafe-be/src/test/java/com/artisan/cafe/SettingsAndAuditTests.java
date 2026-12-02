package com.artisan.cafe;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SettingsAndAuditTests extends IntegrationTestBase {

    @Test
    void luuCauHinhMayInVaDinhMucKiemKhoDungKieu() throws Exception {
        String boss = token("chu");
        mvc.perform(get("/api/admin/settings").header("Authorization", boss))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.key=='printer.paper_width_mm')].value").value(contains(80)));
        try {
            mvc.perform(put("/api/admin/settings").header("Authorization", boss)
                            .contentType(MediaType.APPLICATION_JSON).content("""
                            {"settings": {"printer.receipt_name": " Máy in quầy ",
                                          "printer.paper_width_mm": 58, "printer.auto_print_on_payment": true,
                                          "printer.kitchen_name": "Máy in tem", "inventory.stocktake_loss_limit_percent": 0}}
                            """))
                    .andExpect(status().isOk());
            assertThat(ownerValue("SELECT value #>> '{}' FROM settings WHERE key = 'printer.receipt_name'"))
                    .isEqualTo("Máy in quầy");
            for (String invalid : List.of("\"printer.paper_width_mm\": 59", "\"printer.paper_width_mm\": \"58\"",
                    "\"printer.auto_print_on_payment\": \"true\"", "\"printer.kitchen_name\": 5",
                    "\"inventory.stocktake_loss_limit_percent\": 101", "\"payroll.advance_request_max_vnd\": 1.5")) {
                mvc.perform(put("/api/admin/settings").header("Authorization", boss)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"settings\":{" + invalid + "}}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
            }
        } finally {
            owner("""
                    UPDATE settings SET value = CASE key
                      WHEN 'printer.paper_width_mm' THEN '80'::jsonb
                      WHEN 'printer.auto_print_on_payment' THEN 'false'::jsonb
                      WHEN 'inventory.stocktake_loss_limit_percent' THEN '2'::jsonb
                      ELSE 'null'::jsonb END
                    WHERE key LIKE 'printer.%' OR key = 'inventory.stocktake_loss_limit_percent'
                    """);
        }
    }

    @Test
    void capNhatCaiDatKiemTraKieuKhoangKhoaLaVaXemNhatKyTheoQuyen() throws Exception {
        String chu = token("chu");
        String quanLy = token("quanly");

        // Quản lý (không có USER_MANAGE) không đọc/sửa cài đặt được; không có REPORT_VIEW không đọc audit-logs được
        mvc.perform(get("/api/admin/settings").header("Authorization", quanLy))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/audit-logs").header("Authorization", quanLy))
                .andExpect(status().isForbidden());

        // Tạo nhân viên chỉ có REPORT_VIEW (không có PAYROLL_VIEW) để xác minh không lộ nhật ký lương
        String hash = encoder.encode(PASSWORD);
        owner("INSERT INTO roles (code, name) VALUES ('AUD_REP', 'Xem báo cáo AUD') ON CONFLICT (code) DO NOTHING");
        owner("""
                INSERT INTO role_permissions (role_id, permission_code)
                SELECT id, 'REPORT_VIEW' FROM roles WHERE code = 'AUD_REP' ON CONFLICT DO NOTHING""");
        owner("""
                INSERT INTO employees (code, full_name, position, employment_type, hired_on, username, password_hash)
                VALUES ('AUD_U', 'Kiểm toán', 'Kế toán', 'FULL_TIME', '2026-01-01', 'audu', '%s')
                ON CONFLICT (code) DO NOTHING""".formatted(hash));
        owner("""
                INSERT INTO employee_roles (employee_id, role_id)
                SELECT e.id, r.id FROM employees e JOIN roles r ON r.code = 'AUD_REP'
                WHERE e.code = 'AUD_U' ON CONFLICT DO NOTHING""");
        String acct = token("audu");

        // Khóa lạ -> 400 và không tạo khóa mới
        mvc.perform(put("/api/admin/settings")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings": {"unknown.custom_key": 123}}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        assertThat(ownerValue("SELECT count(*) FROM settings WHERE key = 'unknown.custom_key'")).isEqualTo("0");

        // Sai kiểu (chuỗi cho số nguyên, boolean cho int, ngoài khoảng) -> 400
        mvc.perform(put("/api/admin/settings")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings": {"order.prep_minutes": "mười"}}"""))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/settings")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings": {"order.prep_minutes": 999}}"""))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/settings")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings": {"store.open_time": "25:99"}}"""))
                .andExpect(status().isBadRequest());

        // Đổi hợp lệ: order.prep_minutes -> 12, attendance.allowed_ips -> ["192.168.1.10"]
        String putBody = mvc.perform(put("/api/admin/settings")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings": {"order.prep_minutes": 12, "attendance.allowed_ips": ["192.168.1.10"]}}"""))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        boolean prepUpdated = false;
        for (JsonNode s : json.readTree(putBody)) {
            if ("order.prep_minutes".equals(s.get("key").asString()) && s.get("value").asInt() == 12) {
                prepUpdated = true;
            }
        }
        assertThat(prepUpdated).isTrue();

        // Lọc nhật ký theo phân hệ settings + nhân viên + ngày -> có bản ghi đổi order.prep_minutes
        long chuId = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        String today = LocalDate.now().toString();
        String auditBody = mvc.perform(get("/api/admin/audit-logs")
                        .param("module", "settings")
                        .param("employeeId", String.valueOf(chuId))
                        .param("from", today)
                        .param("to", today)
                        .header("Authorization", acct))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode items = json.readTree(auditBody).get("items");
        assertThat(items.size()).isGreaterThanOrEqualTo(1);
        assertThat(items.toString()).contains("order.prep_minutes");

        // Acct không có PAYROLL_VIEW -> lọc module=payslips trả 0 dòng
        mvc.perform(get("/api/admin/audit-logs")
                        .param("module", "payslips")
                        .header("Authorization", acct))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));

        // Reset lại allowed_ips rỗng và prep_minutes = 10 để không ảnh hưởng test khác
        mvc.perform(put("/api/admin/settings")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings": {"order.prep_minutes": 10, "attendance.allowed_ips": []}}"""))
                .andExpect(status().isOk());
    }
}

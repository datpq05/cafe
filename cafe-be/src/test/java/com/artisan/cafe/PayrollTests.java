package com.artisan.cafe;

import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PayrollTests extends IntegrationTestBase {

    @Test
    void tinhLuongCanhBaoThieuBaoHiemCongChuaDuyetTamUngChotTraVaXuatExcel() throws Exception {
        String chu = token("chu");
        String quanLy = token("quanly");
        String hash = encoder.encode(PASSWORD);
        owner("""
                INSERT INTO employees (code, full_name, position, employment_type, has_insurance, hired_on, username, password_hash)
                VALUES ('PR01', 'Nhân viên Tháng', 'Quản lý', 'FULL_TIME', true, '2026-01-01', 'pr01', '%1$s'),
                       ('PR02', 'Nhân viên Giờ', 'Phục vụ', 'PART_TIME', false, '2026-01-01', 'pr02', '%1$s')
                """.formatted(hash));
        owner("""
                INSERT INTO employee_roles (employee_id, role_id)
                SELECT e.id, r.id FROM employees e JOIN roles r ON r.code = CASE e.code WHEN 'PR01' THEN 'MANAGER' ELSE 'SERVER' END
                WHERE e.code IN ('PR01', 'PR02')
                """);
        long t2Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'PR01'"));
        long t3Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'PR02'"));
        String pr02Token = "Bearer " + json.readTree(
                mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("pr02", PASSWORD))).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString()).get("accessToken").asString();
        long tplId = Long.parseLong(ownerValue("SELECT id FROM shift_templates WHERE code = 'S'"));

        // PR01 đóng bảo hiểm (10.400.000/26 + phụ cấp 500k), PR02 tính theo giờ 26.000/h + phụ cấp 200k
        owner("""
                INSERT INTO compensations (employee_id, valid_from, pay_type, amount, standard_days, allowance)
                VALUES (%d, '2026-01-01', 'MONTHLY', 10400000, 26, 500000),
                       (%d, '2026-01-01', 'HOURLY', 26000, NULL, 200000)
                """.formatted(t2Id, t3Id));

        // Tạo kỳ lương tháng 2027-03-01
        String createRes = mvc.perform(post("/api/admin/payrolls")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"periodMonth\": \"2027-03-01\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long periodId = json.readTree(createRes).get("id").asLong();

        // 1. Chưa cấu hình tỷ lệ bảo hiểm -> 409 SETTING_MISSING
        mvc.perform(post("/api/admin/payrolls/" + periodId + "/calculate").header("Authorization", chu))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETTING_MISSING"));

        // Cấu hình tỷ lệ bảo hiểm
        owner("""
                UPDATE settings SET value = '10.5'::jsonb WHERE key = 'payroll.insurance_employee_percent';
                UPDATE settings SET value = '21.5'::jsonb WHERE key = 'payroll.insurance_employer_percent';
                """);

        // Tạo 1 công APPROVED cho T2, 1 công APPROVED cho T3 (8h), và 1 công OPEN (chưa duyệt) cho T3
        owner("""
                INSERT INTO shift_assignments (employee_id, template_id, work_date, starts_at, ends_at, status)
                VALUES (%d, %d, '2027-03-01', '2027-03-01 06:30+07', '2027-03-01 14:30+07', 'PUBLISHED'),
                       (%d, %d, '2027-03-01', '2027-03-01 06:30+07', '2027-03-01 14:30+07', 'PUBLISHED'),
                       (%d, %d, '2027-03-02', '2027-03-02 06:30+07', '2027-03-02 14:30+07', 'PUBLISHED')
                """.formatted(t2Id, tplId, t3Id, tplId, t3Id, tplId));
        long saT2 = Long.parseLong(ownerValue("SELECT id FROM shift_assignments WHERE employee_id = " + t2Id + " AND work_date = '2027-03-01'"));
        long saT3Ok = Long.parseLong(ownerValue("SELECT id FROM shift_assignments WHERE employee_id = " + t3Id + " AND work_date = '2027-03-01'"));
        long saT3Open = Long.parseLong(ownerValue("SELECT id FROM shift_assignments WHERE employee_id = " + t3Id + " AND work_date = '2027-03-02'"));

        owner("""
                INSERT INTO attendances (employee_id, assignment_id, work_date, check_in, check_out, method, status, approved_by, outside_shift)
                VALUES (%d, %d, '2027-03-01', '2027-03-01 06:30+07', '2027-03-01 14:30+07', 'POS', 'APPROVED', %d, false),
                       (%d, %d, '2027-03-01', '2027-03-01 06:30+07', '2027-03-01 14:30+07', 'POS', 'APPROVED', %d, false)
                """.formatted(t2Id, saT2, t2Id, t3Id, saT3Ok, t2Id));
        owner("""
                INSERT INTO attendances (employee_id, assignment_id, work_date, check_in, check_out, method, status, outside_shift)
                VALUES (%d, %d, '2027-03-02', '2027-03-02 06:30+07', '2027-03-02 14:30+07', 'POS', 'OPEN', false)
                """.formatted(t3Id, saT3Open));

        // 2. Tạo tạm ứng 100.000đ ngày trong tháng 2027-03 cho T2
        owner("""
                INSERT INTO cash_transactions (fund, direction, category_id, amount, business_date, employee_id, note, created_by)
                SELECT 'BANK', 'OUT', id, 100000, '2027-03-05', %d, 'Tạm ứng tháng 3', %d
                FROM expense_categories WHERE code = 'ADVANCE'
                """.formatted(t2Id, t2Id));

        // 3a. PR01 mới có 1 ngày công nên khấu trừ (BH + tạm ứng) > thu nhập -> báo PR01 trong negativeNetEmployees và không lưu số âm
        mvc.perform(post("/api/admin/payrolls/" + periodId + "/calculate").header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.negativeNetEmployees[0]").value("PR01 - Nhân viên Tháng"))
                .andExpect(jsonPath("$.pendingAttendances.length()").value(1))
                .andExpect(jsonPath("$.payslips.length()").value(1));

        // Bổ sung thêm 4 ngày công APPROVED cho T2 -> tổng 5 ngày công (2.000.000 + 500.000 - 1.092.000 - 100.000 = 1.308.000)
        owner("""
                INSERT INTO attendances (employee_id, work_date, check_in, check_out, method, status, approved_by, outside_shift)
                VALUES (%d, '2027-03-02', '2027-03-02 06:30+07', '2027-03-02 14:30+07', 'POS', 'APPROVED', %d, false),
                       (%d, '2027-03-03', '2027-03-03 06:30+07', '2027-03-03 14:30+07', 'POS', 'APPROVED', %d, false),
                       (%d, '2027-03-04', '2027-03-04 06:30+07', '2027-03-04 14:30+07', 'POS', 'APPROVED', %d, false),
                       (%d, '2027-03-05', '2027-03-05 06:30+07', '2027-03-05 14:30+07', 'POS', 'APPROVED', %d, false)
                """.formatted(t2Id, t2Id, t2Id, t2Id, t2Id, t2Id, t2Id, t2Id));

        // 3b. Tính lại lương -> cảnh báo 1 công chưa duyệt, ra đủ 2 phiếu
        String calcRes = mvc.perform(post("/api/admin/payrolls/" + periodId + "/calculate").header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.negativeNetEmployees.length()").value(0))
                .andExpect(jsonPath("$.pendingAttendances.length()").value(1))
                .andExpect(jsonPath("$.payslips.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        JsonNode calcNode = json.readTree(calcRes);
        long t2SlipId = 0L;
        long t3SlipId = 0L;
        for (JsonNode s : calcNode.get("payslips")) {
            if (s.get("employeeId").asLong() == t2Id) {
                t2SlipId = s.get("id").asLong();
                assertThat(s.get("advance").asLong()).isEqualTo(100_000L);
            } else if (s.get("employeeId").asLong() == t3Id) {
                t3SlipId = s.get("id").asLong();
                // 8h * 26k + 200k phụ cấp = 408.000đ
                assertThat(s.get("netPay").asLong()).isEqualTo(408_000L);
            }
        }

        // Nhập thưởng cho T3 rồi tính lại -> thưởng vẫn giữ
        mvc.perform(patch("/api/admin/payslips/" + t3SlipId)
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bonus\": 50000, \"incomeTax\": 0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netPay").value(458000));
        mvc.perform(post("/api/admin/payrolls/" + periodId + "/calculate").header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payslips[?(@.employeeId==" + t3Id + ")].bonus").value(50000));

        // 4. Chốt khi còn công OPEN -> 409 ATTENDANCE_PENDING
        mvc.perform(post("/api/admin/payrolls/" + periodId + "/payslips/send").header("Authorization", chu))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYROLL_LOCKED"));
        mvc.perform(post("/api/admin/payrolls/" + periodId + "/finalize").header("Authorization", chu))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ATTENDANCE_PENDING"));

        // Duyệt công OPEN rồi chốt -> Quản lý bị 403, Chủ quán thành công
        owner("UPDATE attendances SET status = 'APPROVED', approved_by = " + t2Id + " WHERE employee_id = " + t3Id + " AND status = 'OPEN'");
        mvc.perform(post("/api/admin/payrolls/" + periodId + "/calculate").header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingAttendances.length()").value(0));

        mvc.perform(post("/api/admin/payrolls/" + periodId + "/finalize").header("Authorization", quanLy))
                .andExpect(status().isForbidden());

        String finalRes = mvc.perform(post("/api/admin/payrolls/" + periodId + "/finalize").header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period.status").value("FINALIZED"))
                .andReturn().getResponse().getContentAsString();
        long totalNetPay = json.readTree(finalRes).get("period").get("totalNetPay").asLong();

        // 5. Chỉ công bố phiếu đã chốt; nhân viên chỉ xem và xác nhận phiếu của mình sau khi gửi.
        String sendPath = "/api/admin/payrolls/" + periodId + "/payslips/send";
        mvc.perform(post(sendPath).header("Authorization", quanLy))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/me/payslips").header("Authorization", pr02Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/me/payslips/" + t3SlipId + "/confirm").header("Authorization", pr02Token))
                .andExpect(status().isNotFound());
        mvc.perform(post(sendPath).header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sentCount").value(2));
        mvc.perform(post(sendPath).header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sentCount").value(0));
        mvc.perform(get("/api/me/payslips").header("Authorization", pr02Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sentAt").isNotEmpty());
        assertThat(ownerValue("SELECT count(*) FROM audit_log WHERE module = 'payslips' AND record_id = '"
                + t3SlipId + "' AND new_value ->> 'sent_at' IS NOT NULL")).isEqualTo("1");
        mvc.perform(post("/api/me/payslips/" + t2SlipId + "/confirm").header("Authorization", pr02Token))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/me/payslips/" + t3SlipId + "/confirm").header("Authorization", pr02Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmedAt").isNotEmpty());

        // 6. Xuất Excel khớp tổng
        byte[] xlsx = mvc.perform(get("/api/admin/payrolls/" + periodId + "/excel").header("Authorization", chu))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet sheet = wb.getSheetAt(0);
            int lastRow = sheet.getLastRowNum();
            assertThat(Math.round(sheet.getRow(lastRow).getCell(12).getNumericCellValue())).isEqualTo(totalNetPay);
        }

        // 7. Trả lương -> thành PAID và tổng phiếu chi PAYROLL == totalNetPay
        mvc.perform(post("/api/admin/payrolls/" + periodId + "/pay")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fund\": \"BANK\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period.status").value("PAID"));

        assertThat(Long.parseLong(ownerValue("""
                SELECT coalesce(sum(ct.amount), 0)
                FROM cash_transactions ct JOIN expense_categories ec ON ec.id = ct.category_id
                WHERE ec.code = 'PAYROLL' AND ct.note LIKE '%2027-03%'
                """))).isEqualTo(totalNetPay);

        // 8. API tạm ứng của chủ quán
        mvc.perform(post("/api/admin/employees/" + t3Id + "/advances")
                        .header("Authorization", chu)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fund\": \"BANK\", \"amount\": 150000, \"note\": \"Tạm ứng thử\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").isNotEmpty());
        assertThat(ownerValue("SELECT ec.code FROM cash_transactions ct JOIN expense_categories ec ON ec.id = ct.category_id WHERE ct.employee_id = " + t3Id + " ORDER BY ct.id DESC LIMIT 1"))
                .isEqualTo("ADVANCE");
    }
}

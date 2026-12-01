package com.artisan.cafe;

import com.artisan.cafe.dto.request.OpenCashShiftRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AttendanceTests extends IntegrationTestBase {

    @Test
    void chamCongTrongCaNgoaiCaChongLapKiemTraIpVaSuaDuyetTangCa() throws Exception {
        String quanLy = token("quanly");
        String phucVu = token("phucvu");
        long t3Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T3'"));
        long t4Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T4'"));

        // 1. Không có ca -> chấm vào vẫn ghi, gắn cờ outsideShift = true và lưu IP
        String outRes = mvc.perform(post("/api/me/check-in")
                        .header("Authorization", phucVu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"method": "PHONE"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.outsideShift").value(true))
                .andExpect(jsonPath("$.ip").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        long attId = json.readTree(outRes).get("id").asLong();

        // 2. Đã chấm vào -> chấm vào lần nữa trả 409
        mvc.perform(post("/api/me/check-in")
                        .header("Authorization", phucVu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"method": "PHONE"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ATTENDANCE_ALREADY_OPEN"));

        // Chấm ra để dọn phiên mở
        mvc.perform(post("/api/me/check-out")
                        .header("Authorization", phucVu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkOut").isNotEmpty());

        // 3. Có ca PUBLISHED bắt đầu trong 30 phút tới -> chấm vào tự gắn ca (outsideShift = false)
        long tplId = Long.parseLong(ownerValue("SELECT id FROM shift_templates WHERE code = 'S'"));
        owner("""
                INSERT INTO shift_assignments (employee_id, template_id, work_date, starts_at, ends_at, status)
                VALUES (%d, %d, business_date() + 10, now() + interval '30 minutes', now() + interval '4 hours 30 minutes', 'PUBLISHED')
                """.formatted(t3Id, tplId));

        String inShiftRes = mvc.perform(post("/api/me/check-in")
                        .header("Authorization", phucVu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"method": "POS"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.outsideShift").value(false))
                .andExpect(jsonPath("$.assignmentId").isNumber())
                .andReturn().getResponse().getContentAsString();
        long shiftAttId = json.readTree(inShiftRes).get("id").asLong();
        String workDate = json.readTree(inShiftRes).get("workDate").asString();

        // 4. Quản lý sửa công phải có lý do; cập nhật checkOut và tính missingMinutes
        mvc.perform(patch("/api/admin/attendances/" + shiftAttId)
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkOut": "%sT15:00:00+07:00"}
                                """.formatted(workDate)))
                .andExpect(status().isBadRequest());

        // Tạo bản ghi mở thiếu giờ ra cho T4 cùng ngày workDate để thử approve-day
        owner("""
                INSERT INTO attendances (employee_id, work_date, check_in, method, outside_shift)
                VALUES (%d, '%s', now() - interval '1 hour', 'POS', true)
                """.formatted(t4Id, workDate));

        String futureCheckOut = java.time.OffsetDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .plusHours(2).toString();
        mvc.perform(patch("/api/admin/attendances/" + shiftAttId)
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkOut": "%s", "editReason": "Nhân viên quên chấm ra"}
                                """.formatted(futureCheckOut)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.editReason").value("Nhân viên quên chấm ra"))
                .andExpect(jsonPath("$.workedMinutes").isNumber());

        // 5. Duyệt tăng ca cho công chưa duyệt
        mvc.perform(post("/api/admin/attendances/" + shiftAttId + "/overtime")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"overtimeMinutes": 30}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overtimeMinutes").value(30));

        // 6. Duyệt cả ngày -> duyệt người đủ giờ ra, liệt kê người còn thiếu giờ ra (T4)
        String approveRes = mvc.perform(post("/api/admin/attendances/approve-day")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date": "%s"}
                                """.formatted(workDate)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode approveNode = json.readTree(approveRes);
        assertThat(approveNode.get("approvedCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(approveNode.get("missingCheckOut").size()).isEqualTo(1);
        assertThat(approveNode.get("missingCheckOut").get(0).get("employeeId").asLong()).isEqualTo(t4Id);

        // 7. Công đã duyệt -> sửa trả 409 ATTENDANCE_LOCKED
        mvc.perform(patch("/api/admin/attendances/" + shiftAttId)
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkOut": "%s", "editReason": "Sửa lại"}
                                """.formatted(futureCheckOut)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ATTENDANCE_LOCKED"));

        // 8. Kiểm tra FR-003: setting attendance.allowed_ips khác rỗng chặn IP lạ (403)
        owner("""
                UPDATE settings SET value = '["10.99.99.99"]'::jsonb WHERE key = 'attendance.allowed_ips'
                """);
        try {
            mvc.perform(post("/api/me/check-in")
                            .header("Authorization", phucVu)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ATTENDANCE_IP_BLOCKED"));
        } finally {
            owner("UPDATE settings SET value = '[]'::jsonb WHERE key = 'attendance.allowed_ips'");
        }
    }

    @Test
    void moCaKetVoiClockInTuDongChamCongVaDiemTinhPhutThieuDung() throws Exception {
        String chu = token("chu");
        // Kiểm tra nối clockIn khi mở ca két (feature 004)
        OpenCashShiftRequest openReq = new OpenCashShiftRequest();
        openReq.setRegister("POS-HR-TEST");
        openReq.setOpeningCash(500000L);
        openReq.setClockIn(true);

        mvc.perform(post("/api/pos/cash-shifts")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(openReq)))
                .andExpect(status().isCreated());

        long t1Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        assertThat(ownerValue("SELECT count(*) FROM attendances WHERE employee_id = " + t1Id + " AND check_out IS NULL"))
                .isEqualTo("1");

        // Xem công của tôi và kết thúc ca chấm công mở
        mvc.perform(get("/api/me/attendances").header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].method").value("POS"));
    }
}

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

class ScheduleTests extends IntegrationTestBase {

    @Test
    void xepCaChepTuanCongBoCanhBaoThieuNguoiVaHuyCa() throws Exception {
        String quanLy = token("quanly");
        String phucVu = token("phucvu");
        long t3Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T3'"));
        long t2Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T2'"));

        // 1. Tạo mẫu ca có min_staff theo vị trí
        String tplRes = mvc.perform(post("/api/admin/shift-templates")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "K1",
                                  "name": "Ca sáng kiểm thử",
                                  "startTime": "06:30:00",
                                  "endTime": "11:30:00",
                                  "minStaff": {"Phục vụ": 2}
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long tplId = json.readTree(tplRes).get("id").asLong();

        // Thêm mẫu ca chồng giờ để kiểm tra 409 chỉ rõ người và ngày
        mvc.perform(post("/api/admin/shift-templates")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "K2",
                                  "name": "Ca trưa chồng giờ",
                                  "startTime": "09:00:00",
                                  "endTime": "14:00:00",
                                  "minStaff": {}
                                }
                                """))
                .andExpect(status().isCreated());

        // 2. Xếp ca nháp cho T3 ngày 2027-01-04 (Thứ 2)
        mvc.perform(put("/api/admin/schedule/cells")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cells": [{"employeeId": %d, "date": "2027-01-04", "templateCode": "K1"}]}
                                """.formatted(t3Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignments.length()").value(1));

        // 3. Ca chồng giờ trả 409 và chỉ rõ tên người + ngày
        mvc.perform(put("/api/admin/schedule/cells")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cells": [{"employeeId": %d, "date": "2027-01-04", "templateCode": "K2"}]}
                                """.formatted(t3Id)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SHIFT_OVERLAP"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Phục vụ")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("2027-01-04")));

        // 4. Lịch nháp: nhân viên KHÔNG thấy ở /api/me/schedule
        mvc.perform(get("/api/me/schedule?week=2027-01-04").header("Authorization", phucVu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 5. Xem tuần ở admin có cảnh báo thiếu người theo min_staff (cần 2 Phục vụ, mới xếp 1)
        mvc.perform(get("/api/admin/schedule?week=2027-01-04").header("Authorization", quanLy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.understaffedWarnings[?(@.workDate=='2027-01-04' && @.templateCode=='K1' && @.position=='Phục vụ')].actual").value(1));

        // 6. Công bố lịch -> nhân viên thấy ca
        mvc.perform(post("/api/admin/schedule/publish")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"week": "2027-01-04"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedCount").value(1));

        mvc.perform(get("/api/me/schedule?week=2027-01-04").header("Authorization", phucVu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].templateCode").value("K1"));

        // 7. Chép tuần 2027-01-04 sang tuần 2027-01-11; tạo 1 người nghỉ phép để kiểm tra bỏ qua và báo cáo
        mvc.perform(put("/api/admin/schedule/cells")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cells": [{"employeeId": %d, "date": "2027-01-05", "templateCode": "K1"}]}
                                """.formatted(t2Id)))
                .andExpect(status().isOk());

        // T2 xin nghỉ ngày 2027-01-12 và được duyệt
        String leaveRes = mvc.perform(post("/api/me/leaves")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fromDate": "2027-01-12", "toDate": "2027-01-12", "kind": "PAID", "reason": "Việc riêng"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long leaveId = json.readTree(leaveRes).get("id").asLong();
        mvc.perform(post("/api/admin/leaves/" + leaveId + "/approve")
                        .header("Authorization", quanLy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Xếp ca trực tiếp vào ngày nghỉ phép -> 409 ON_LEAVE
        mvc.perform(put("/api/admin/schedule/cells")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cells": [{"employeeId": %d, "date": "2027-01-12", "templateCode": "K1"}]}
                                """.formatted(t2Id)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ON_LEAVE"));

        // Chép tuần -> chép T3 (1 ca), bỏ qua T2 (đang nghỉ phép 2027-01-12)
        String copyRes = mvc.perform(post("/api/admin/schedule/copy-week")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetWeek": "2027-01-11"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode copyNode = json.readTree(copyRes);
        assertThat(copyNode.get("copiedCount").asInt()).isEqualTo(1);
        assertThat(copyNode.get("skipped").size()).isEqualTo(1);
        assertThat(copyNode.get("skipped").get(0).get("reason").asString()).isEqualTo("ON_LEAVE");

        // Dọn minStaff để không ảnh hưởng kiểm thử khác
        mvc.perform(put("/api/admin/shift-templates/" + tplId)
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "K1", "name": "Ca sáng kiểm thử", "startTime": "06:30:00", "endTime": "11:30:00", "minStaff": {}}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void xinDoiCaDongYVaDuyetHoacTuChoiChongGio() throws Exception {
        String chu = token("chu");
        String quanLy = token("quanly");
        String phucVu = token("phucvu");
        long t3Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T3'"));
        String hash = encoder.encode(PASSWORD);
        owner("""
                INSERT INTO employees (code, full_name, position, employment_type, hired_on, username, password_hash)
                VALUES ('SW01', 'Đồng nghiệp đổi ca', 'Phục vụ', 'PART_TIME', '2026-01-01', 'sw01', '%s')
                ON CONFLICT (code) DO NOTHING
                """.formatted(hash));
        owner("""
                INSERT INTO employee_roles (employee_id, role_id)
                SELECT e.id, r.id FROM employees e, roles r
                WHERE e.code = 'SW01' AND r.code = 'SERVER'
                ON CONFLICT DO NOTHING
                """);
        long peerId = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'SW01'"));
        String peerToken = token("sw01");

        // Xếp ca S ngày 2027-02-01 cho T3, và ca S ngày 2027-02-02 cho SW01
        mvc.perform(put("/api/admin/schedule/cells")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "cells": [
                                    {"employeeId": %d, "date": "2027-02-01", "templateCode": "S"},
                                    {"employeeId": %d, "date": "2027-02-02", "templateCode": "S"}
                                  ]
                                }
                                """.formatted(t3Id, peerId)))
                .andExpect(status().isOk());

        long shiftFeb01Id = Long.parseLong(ownerValue(
                "SELECT id FROM shift_assignments WHERE employee_id = " + t3Id + " AND work_date = '2027-02-01' AND status <> 'CANCELLED'"));
        long shiftFeb02Id = Long.parseLong(ownerValue(
                "SELECT id FROM shift_assignments WHERE employee_id = " + peerId + " AND work_date = '2027-02-02' AND status <> 'CANCELLED'"));

        // T3 xin đổi ca 2027-02-01 với SW01
        String swapRes = mvc.perform(post("/api/me/swaps")
                        .header("Authorization", phucVu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assignmentId": %d, "swapWithEmployeeId": %d}
                                """.formatted(shiftFeb01Id, peerId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andReturn().getResponse().getContentAsString();
        long swapId = json.readTree(swapRes).get("id").asLong();

        // Quản lý duyệt trước khi đồng nghiệp đồng ý -> 409 SWAP_INVALID
        mvc.perform(post("/api/admin/swaps/" + swapId + "/approve")
                        .header("Authorization", quanLy))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SWAP_INVALID"));

        // SW01 đồng ý nhận ca -> Quản lý duyệt -> Ca chuyển sang SW01
        mvc.perform(post("/api/me/swaps/" + swapId + "/accept")
                        .header("Authorization", peerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mvc.perform(post("/api/admin/swaps/" + swapId + "/approve")
                        .header("Authorization", quanLy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        assertThat(ownerValue("SELECT employee_id FROM shift_assignments WHERE id = " + shiftFeb01Id))
                .isEqualTo(Long.toString(peerId));

        // Đổi ca gây chồng giờ (T3 đã có ca S ngày 2027-02-02, SW01 xin chuyển ca S ngày 2027-02-02 sang T3 -> 409)
        mvc.perform(put("/api/admin/schedule/cells")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cells": [{"employeeId": %d, "date": "2027-02-02", "templateCode": "S"}]}
                                """.formatted(t3Id)))
                .andExpect(status().isOk());

        String conflictSwap = mvc.perform(post("/api/me/swaps")
                        .header("Authorization", peerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assignmentId": %d, "swapWithEmployeeId": %d}
                                """.formatted(shiftFeb02Id, t3Id)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long conflictSwapId = json.readTree(conflictSwap).get("id").asLong();
        mvc.perform(post("/api/me/swaps/" + conflictSwapId + "/accept")
                        .header("Authorization", phucVu))
                .andExpect(status().isOk());

        mvc.perform(post("/api/admin/swaps/" + conflictSwapId + "/approve")
                        .header("Authorization", chu))
                .andExpect(status().isConflict());
    }
}

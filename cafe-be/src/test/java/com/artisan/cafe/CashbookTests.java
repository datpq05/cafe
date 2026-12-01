package com.artisan.cafe;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.dto.request.CreateCashTransactionRequest;
import com.artisan.cafe.dto.request.ReverseCashTransactionRequest;
import com.artisan.cafe.support.ReportFixtures;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CashbookTests extends IntegrationTestBase {

    @Test
    void thuChiDaoPhieuKiemTraCaKetVaTongHopSoDuQuy() throws Exception {
        String chu = token("chu");
        String quanLy = token("quanly");
        String phucVu = token("phucvu");

        long t1Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        ReportFixtures fx = new ReportFixtures(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());

        // Tạo tài khoản chỉ có REPORT_VIEW (không có PAYROLL_VIEW)
        String hash = encoder.encode(PASSWORD);
        owner("""
                INSERT INTO roles (code, name) VALUES ('REPORT_ONLY_CB', 'Kế toán CB')
                ON CONFLICT (code) DO NOTHING""");
        owner("""
                INSERT INTO role_permissions (role_id, permission_code)
                SELECT id, 'REPORT_VIEW' FROM roles WHERE code = 'REPORT_ONLY_CB'
                ON CONFLICT DO NOTHING""");
        owner("""
                INSERT INTO employees (code, full_name, position, employment_type, hired_on, username, password_hash)
                VALUES ('CB_ACCT', 'Kế toán', 'Kế toán', 'FULL_TIME', '2026-01-01', 'cbacct', '%s')
                ON CONFLICT (code) DO NOTHING""".formatted(hash));
        owner("""
                INSERT INTO employee_roles (employee_id, role_id)
                SELECT e.id, r.id FROM employees e JOIN roles r ON r.code = 'REPORT_ONLY_CB'
                WHERE e.code = 'CB_ACCT' ON CONFLICT DO NOTHING""");
        String acct = token("cbacct");

        // Quyền danh sách ca két: quanLy (CASH_APPROVE) ok, phucVu -> 403
        mvc.perform(get("/api/admin/cash-shifts").header("Authorization", quanLy))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/cash-shifts").header("Authorization", phucVu))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/funds").header("Authorization", quanLy))
                .andExpect(status().isForbidden());

        // Đọc số dư trước khi tạo giao dịch
        Map<String, Long> beforeFunds = readFunds(acct);

        // Chi tiền mặt khi chưa có ca mở ở quầy POS-CB-NONE -> 409 CASH_SHIFT_CLOSED
        CreateCashTransactionRequest noShiftReq = new CreateCashTransactionRequest();
        noShiftReq.setFund(CashFund.CASH);
        noShiftReq.setDirection(CashDirection.OUT);
        noShiftReq.setCategoryCode("UTILITIES");
        noShiftReq.setAmount(120_000L);
        noShiftReq.setRegister("POS-CB-NONE");
        noShiftReq.setNote("Trả tiền điện");
        mvc.perform(post("/api/admin/cash-transactions")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(noShiftReq)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_SHIFT_CLOSED"));

        // Mở ca két POS-CB-1, chi 120k, đảo phiếu 1 lần, thử đảo lại -> 409
        long shiftId = fx.openCashShift("POS-CB-1", t1Id, 500_000L);
        noShiftReq.setRegister("POS-CB-1");
        String createdBody = mvc.perform(post("/api/admin/cash-transactions")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(noShiftReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cashShiftId").value(shiftId))
                .andReturn().getResponse().getContentAsString();
        long txId = json.readTree(createdBody).get("id").asLong();

        ReverseCashTransactionRequest revReq = new ReverseCashTransactionRequest();
        revReq.setNote("Nhập nhầm số tiền");
        String revBody = mvc.perform(post("/api/admin/cash-transactions/" + txId + "/reverse")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(revReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.direction").value("IN"))
                .andExpect(jsonPath("$.reversesId").value(txId))
                .andReturn().getResponse().getContentAsString();
        long revId = json.readTree(revBody).get("id").asLong();

        // Đảo lại phiếu gốc lần 2 -> 409; đảo phiếu đảo -> 409
        mvc.perform(post("/api/admin/cash-transactions/" + txId + "/reverse")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_TX_ALREADY_REVERSED"));
        mvc.perform(post("/api/admin/cash-transactions/" + revId + "/reverse")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_TX_ALREADY_REVERSED"));

        // Bơm 500k vào BANK qua TRANSFER + chi tạm ứng 200k từ BANK (có employee_id)
        CreateCashTransactionRequest bankIn = new CreateCashTransactionRequest();
        bankIn.setFund(CashFund.BANK);
        bankIn.setDirection(CashDirection.IN);
        bankIn.setCategoryCode("TRANSFER");
        bankIn.setAmount(500_000L);
        bankIn.setNote("Nạp quỹ đầu kỳ");
        mvc.perform(post("/api/admin/cash-transactions")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(bankIn)))
                .andExpect(status().isCreated());

        owner("""
                INSERT INTO cash_transactions (fund, direction, category_id, amount, employee_id, note, created_by)
                SELECT 'BANK', 'OUT', id, 200000, %d, 'Tạm ứng cb', %d FROM expense_categories WHERE code = 'ADVANCE'
                """.formatted(t1Id, t1Id));

        // Kiểm tra acct (thiếu PAYROLL_VIEW) vẫn thấy số dư BANK tăng đúng +500k - 200k = +300k, CASH không đổi (đã đảo)
        Map<String, Long> afterFunds = readFunds(acct);
        assertThat(afterFunds.get("CASH")).isEqualTo(beforeFunds.get("CASH"));
        assertThat(afterFunds.get("BANK")).isEqualTo(beforeFunds.get("BANK") + 300_000L);
    }

    private Map<String, Long> readFunds(String token) throws Exception {
        String body = mvc.perform(get("/api/admin/funds").header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Map<String, Long> out = new HashMap<>();
        for (JsonNode n : json.readTree(body)) {
            out.put(n.get("fund").asString(), n.get("balance").asLong());
        }
        return out;
    }
}

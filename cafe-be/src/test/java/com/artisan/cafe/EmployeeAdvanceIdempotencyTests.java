package com.artisan.cafe;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmployeeAdvanceIdempotencyTests extends IntegrationTestBase {

    private String boss;
    private String path;
    private String key;
    private String note;
    private long employeeId;

    @BeforeEach
    void prepareAdvance() throws Exception {
        boss = token("chu");
        employeeId = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T3'"));
        path = "/api/admin/employees/" + employeeId + "/advances";
        key = UUID.randomUUID().toString();
        note = "B4-" + UUID.randomUUID();
    }

    @Test
    void soTienThapPhanBiTuChoiKhongLamTron() throws Exception {
        send(boss, key, "{\"fund\":\"BANK\",\"amount\":150000.9,\"note\":\"" + note + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        assertThat(advanceCount()).isEqualTo("0");
    }

    @Test
    void guiLaiCungKhoaChiTaoMotPhieuChiVaMotNhatKy() throws Exception {
        String body = body("BANK", 150000);
        var first = send(boss, key, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").isNotEmpty()).andReturn().getResponse();
        var replay = send(boss, key, body).andExpect(status().isCreated()).andReturn().getResponse();
        assertThat(json.readTree(replay.getContentAsString())).isEqualTo(json.readTree(first.getContentAsString()));

        // Thứ tự thuộc tính và khoảng trắng không làm thay đổi dấu vân tay JSON.
        var reordered = send(boss, key,
                "{\"note\":\"" + note + "\", \"amount\":150000, \"fund\":\"BANK\"}")
                .andExpect(status().isCreated()).andReturn().getResponse();
        assertThat(json.readTree(reordered.getContentAsString())).isEqualTo(json.readTree(first.getContentAsString()));
        assertThat(advanceCount()).isEqualTo("1");

        long cashId = json.readTree(first.getContentAsString()).get("id").asLong();
        long ownerId = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        assertThat(ownerValue("""
                SELECT count(*) FROM audit_log WHERE module = 'cash_transactions'
                  AND record_id = '%d' AND employee_id = %d AND created_at IS NOT NULL
                  AND old_value IS NULL AND new_value ->> 'amount' = '150000'
                  AND new_value ->> 'employee_id' = '%d' AND new_value ->> 'direction' = 'OUT'
                """.formatted(cashId, ownerId, employeeId))).isEqualTo("1");
    }

    @Test
    void cungKhoaKhacNoiDungBiTuChoiKhongChiThem() throws Exception {
        send(boss, key, body("BANK", 150000)).andExpect(status().isCreated());
        for (String changed : new String[]{
                body("BANK", 150001),
                body("CASH", 150000),
                body("BANK", 150000).replace(note, note + "-changed")}) {
            send(boss, key, changed).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("IDEMPOTENCY_MISMATCH"));
        }
        assertThat(advanceCount()).isEqualTo("1");
    }

    @Test
    void thieuHoacSaiHeaderBiTuChoiTruocKhiChi() throws Exception {
        for (String invalid : new String[]{null, "", "not-a-uuid", "1-1-1-1-1"}) {
            send(boss, invalid, body("BANK", 150000)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        assertThat(advanceCount()).isEqualTo("0");
    }

    @Test
    void soTienBienMotDongDuocGiuNguyenKhiPhatLai() throws Exception {
        // Tiền đã là số nguyên VND: ghi nguyên 1 đồng, không có phép chia hay làm tròn.
        send(boss, key, body("BANK", 1)).andExpect(status().isCreated());
        send(boss, key, body("BANK", 1)).andExpect(status().isCreated());
        assertThat(advanceCount()).isEqualTo("1");
        assertThat(ownerValue("SELECT amount FROM cash_transactions WHERE note = '" + note + "'")).isEqualTo("1");
    }

    @Test
    void loiDuLieuVaCaKetKhongGiuKhoaHayGhiPhieuChi() throws Exception {
        for (long invalid : new long[]{0, -1}) {
            send(boss, key, body("BANK", invalid)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        send(boss, key, body("CASH", 150000).replace("}", ",\"register\":\"" + note + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_SHIFT_CLOSED"));
        assertThat(advanceCount()).isEqualTo("0");
        assertThat(ownerValue("SELECT count(*) FROM request_keys WHERE key = '" + key + "'")).isEqualTo("0");
        send(boss, key, body("BANK", 150000)).andExpect(status().isCreated());
        assertThat(advanceCount()).isEqualTo("1");
    }

    @Test
    void nguoiKhongCoQuyenKhongDuocChiHoacDocLaiKetQua() throws Exception {
        String manager = token("quanly");
        send(manager, key, body("BANK", 150000)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
        assertThat(advanceCount()).isEqualTo("0");
        send(boss, key, body("BANK", 150000)).andExpect(status().isCreated());
        send(manager, key, body("BANK", 150000)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
        assertThat(advanceCount()).isEqualTo("1");
    }

    private String body(String fund, long amount) {
        return "{\"fund\":\"" + fund + "\",\"amount\":" + amount + ",\"note\":\"" + note + "\"}";
    }

    private ResultActions send(String auth, String requestKey, String body) throws Exception {
        var request = post(path).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(body);
        if (requestKey != null) {
            request.header("Idempotency-Key", requestKey);
        }
        return mvc.perform(request);
    }

    private String advanceCount() throws Exception {
        return ownerValue("""
                SELECT count(*) FROM cash_transactions ct JOIN expense_categories ec ON ec.id = ct.category_id
                WHERE ec.code = 'ADVANCE' AND ct.employee_id = %d AND ct.note LIKE '%s%%'
                """.formatted(employeeId, note));
    }
}

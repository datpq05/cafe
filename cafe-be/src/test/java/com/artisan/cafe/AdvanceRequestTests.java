package com.artisan.cafe;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdvanceRequestTests extends IntegrationTestBase {

    @Test
    void haiGiaoDichDuyetDongThoiChiChiMotLan() throws Exception {
        String staff = token("phucvu");
        String boss = token("chu");
        long id = requestId(staff, "123456");
        String path = "/api/admin/advance-requests/" + id + "/approve";
        var started = new CountDownLatch(2);
        try (var connection = DriverManager.getConnection(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
             var executor = Executors.newFixedThreadPool(2)) {
            connection.setAutoCommit(false);
            try (var statement = connection.createStatement()) {
                statement.executeQuery("SELECT id FROM advance_requests WHERE id = " + id + " FOR UPDATE");
            }
            var task = (java.util.concurrent.Callable<Integer>) () -> {
                started.countDown();
                return decision(boss, path, "{\"fund\":\"BANK\"}").andReturn().getResponse().getStatus();
            };
            var a = executor.submit(task);
            var b = executor.submit(task);
            try {
                assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
                // Cả hai giao dịch phải thực sự đợi khóa hàng trước khi nhả, không chỉ khởi chạy hai thread.
                await().atMost(20, TimeUnit.SECONDS).untilAsserted(() -> assertThat(Long.parseLong(ownerValue("""
                        SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'
                        AND lower(query) LIKE '%advance_requests%' AND lower(query) LIKE '%for%update%'
                        """))).isGreaterThanOrEqualTo(2));
            } finally {
                connection.commit();
            }
            assertThat(java.util.List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        assertThat(ownerValue("SELECT count(*) FROM cash_transactions WHERE amount = 123456 AND employee_id = "
                + "(SELECT employee_id FROM advance_requests WHERE id = " + id + ")")).isEqualTo("1");
        assertThat(ownerValue("SELECT count(*) FROM cash_transactions WHERE id = "
                + "(SELECT cash_transaction_id FROM advance_requests WHERE id = " + id + ")")).isEqualTo("1");
        assertThat(ownerValue("SELECT count(*) FROM audit_log WHERE module = 'advance_requests' AND record_id = '"
                + id + "' AND old_value->>'status' = 'PENDING' AND new_value->>'status' = 'APPROVED'"))
                .isEqualTo("1");
    }

    @Test
    void guiDuyetLapPhieuChiMotLanVaTuChoiTheoHanMuc() throws Exception {
        String staff = token("phucvu");
        String boss = token("chu");
        String manager = token("quanly");
        long employeeId = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T3'"));
        long ownerId = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));

        for (String invalid : new String[]{"0", "-1", "1.5", "\"1000\"", "9223372036854775808"}) {
            submit(staff, invalid).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        submit(staff, "1000001").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADVANCE_LIMIT_EXCEEDED"));

        long id = requestId(staff, "1000000");
        mvc.perform(get("/api/me/advance-requests").header("Authorization", staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id));
        mvc.perform(get("/api/me/advance-requests").header("Authorization", manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/admin/advance-requests").header("Authorization", manager))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/advance-requests").header("Authorization", boss).param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].employeeId").value(employeeId));

        String approve = "/api/admin/advance-requests/" + id + "/approve";
        decision(manager, approve, "{\"fund\":\"BANK\"}").andExpect(status().isForbidden());
        decision(boss, approve, "{\"fund\":\"BANK\",\"cashShiftId\":1}").andExpect(status().isBadRequest());
        owner("UPDATE settings SET value = '999999' WHERE key = 'payroll.advance_request_max_vnd'");
        try {
            decision(boss, approve, "{\"fund\":\"BANK\"}").andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ADVANCE_LIMIT_EXCEEDED"));
        } finally {
            owner("UPDATE settings SET value = '1000000' WHERE key = 'payroll.advance_request_max_vnd'");
        }
        String approvalKey = UUID.randomUUID().toString();
        var approved = decision(boss, approve, "{\"fund\":\"BANK\"}", approvalKey)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedBy").value(ownerId))
                .andReturn();
        long cashId = json.readTree(approved.getResponse().getContentAsString()).get("cashTransactionId").asLong();
        decision(boss, approve, "{\"fund\":\"BANK\"}", approvalKey).andExpect(status().isOk())
                .andExpect(jsonPath("$.cashTransactionId").value(cashId));
        decision(boss, approve, "{\"fund\":\"CASH\"}", approvalKey).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_MISMATCH"));
        decision(boss, approve, "{\"fund\":\"BANK\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADVANCE_REQUEST_DECIDED"));
        assertThat(ownerValue("""
                SELECT count(*) FROM cash_transactions ct JOIN expense_categories ec ON ec.id = ct.category_id
                WHERE ec.code = 'ADVANCE' AND ct.employee_id = %d AND ct.amount = 1000000
                """.formatted(employeeId))).isEqualTo("1");
        assertThat(ownerValue("""
                SELECT old_value ->> 'status' FROM audit_log WHERE module = 'advance_requests'
                AND record_id = '%d' AND employee_id = %d AND new_value ->> 'status' = 'APPROVED'
                """.formatted(id, ownerId))).isEqualTo("PENDING");

        long rejectedId = requestId(staff, "1");
        String reject = "/api/admin/advance-requests/" + rejectedId + "/reject";
        decision(boss, reject, "{\"reason\":\"   \"}").andExpect(status().isBadRequest());
        decision(boss, reject, "{\"reason\":\"Chưa đến kỳ\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Chưa đến kỳ"));
        decision(boss, "/api/admin/advance-requests/" + rejectedId + "/approve", "{\"fund\":\"BANK\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADVANCE_REQUEST_DECIDED"));
    }

    private ResultActions submit(String staff, String amount) throws Exception {
        return decision(staff, "/api/me/advance-requests",
                "{\"amount\":" + amount + ",\"reason\":\"Chi phí cá nhân\"}");
    }

    private long requestId(String staff, String amount) throws Exception {
        var created = submit(staff, amount).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")).andReturn();
        return json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
    }

    private ResultActions decision(String auth, String path, String body) throws Exception {
        return decision(auth, path, body, UUID.randomUUID().toString());
    }

    private ResultActions decision(String auth, String path, String body, String key) throws Exception {
        return mvc.perform(post(path).header("Authorization", auth)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}

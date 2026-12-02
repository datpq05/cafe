package com.artisan.cafe;

import com.artisan.cafe.configuration.CustomerAuthentication;
import com.artisan.cafe.configuration.StaffAuthentication;
import com.artisan.cafe.service.ShiftService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MySwapsTests extends IntegrationTestBase {

    @Autowired
    ShiftService shifts;

    @Test
    void chiThayYeuCauGuiVaNhanKemCaVaCoThaoTac() throws Exception {
        long a = employee("B3A");
        long b = employee("B3B");
        long c = employee("B3C");
        employee("B3D");
        long boss = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        long outgoing = createSwap(a, b, "2028-03-06");
        long incoming = createSwap(b, a, "2028-03-07");
        long unrelated = createSwap(c, boss, "2028-03-08");
        String staff = token("B3A");
        String peer = token("B3B");

        mvc.perform(get("/api/me/swaps").header("Authorization", staff)
                        .param("employeeId", Long.toString(c)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(incoming))
                .andExpect(jsonPath("$[0].workDate").value("2028-03-07"))
                .andExpect(jsonPath("$[0].templateCode").value("S"))
                .andExpect(jsonPath("$[0].startsAt").exists())
                .andExpect(jsonPath("$[0].endsAt").exists())
                .andExpect(jsonPath("$[0].assignmentId").isNumber())
                .andExpect(jsonPath("$[0].requestedBy").value(b))
                .andExpect(jsonPath("$[0].requestedByName").value("B3B"))
                .andExpect(jsonPath("$[0].swapWith").value(a))
                .andExpect(jsonPath("$[0].swapWithName").value("B3A"))
                .andExpect(jsonPath("$[0].status").value("REQUESTED"))
                .andExpect(jsonPath("$[0].canAccept").value(true))
                .andExpect(jsonPath("$[0].canDecline").value(true))
                .andExpect(jsonPath("$[0].canCancel").value(false))
                .andExpect(jsonPath("$[1].id").value(outgoing))
                .andExpect(jsonPath("$[1].canAccept").value(false))
                .andExpect(jsonPath("$[1].canDecline").value(false))
                .andExpect(jsonPath("$[1].canCancel").value(true));
        mvc.perform(get("/api/me/swaps").header("Authorization", token("B3C")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(unrelated));
        mvc.perform(get("/api/me/swaps").header("Authorization", token("B3D")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        mvc.perform(post("/api/me/swaps/" + incoming + "/accept").header("Authorization", staff))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me/swaps").header("Authorization", staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$[0].canAccept").value(false))
                .andExpect(jsonPath("$[0].canDecline").value(true));
        mvc.perform(post("/api/admin/swaps/" + incoming + "/approve").header("Authorization", token("chu")))
                .andExpect(status().isOk());
        // History remains visible to the original sender even after the assignment changes owner.
        for (String auth : List.of(staff, peer)) {
            mvc.perform(get("/api/me/swaps").header("Authorization", auth))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].status").value("APPROVED"))
                    .andExpect(jsonPath("$[0].canAccept").value(false))
                    .andExpect(jsonPath("$[0].canDecline").value(false))
                    .andExpect(jsonPath("$[0].canCancel").value(false));
        }
        mvc.perform(post("/api/me/swaps/" + outgoing + "/accept").header("Authorization", token("B3C")))
                .andExpect(status().isForbidden());
        assertThat(ownerValue("SELECT status FROM shift_swap_requests WHERE id = " + outgoing))
                .isEqualTo("REQUESTED");
    }

    @Test
    void khongDangNhapHoacPhienKhachKhongDuocDoc() throws Exception {
        mvc.perform(get("/api/me/swaps")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get("/api/me/swaps").with(authentication(new CustomerAuthentication(1L))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
    }

    @Test
    void serviceKhongChoTruyenMaNhanVienKhac() throws Exception {
        long self = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T3'"));
        try {
            SecurityContextHolder.getContext().setAuthentication(new StaffAuthentication(self, List.of()));
            assertThatThrownBy(() -> shifts.mySwaps(self + 10000)).isInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private long employee(String code) throws Exception {
        owner("""
                INSERT INTO employees (code, full_name, position, employment_type, hired_on, username, password_hash)
                VALUES ('%1$s', '%1$s', 'Phục vụ', 'PART_TIME', '2026-01-01', '%1$s', '%2$s')
                """.formatted(code, encoder.encode(PASSWORD)));
        owner("""
                INSERT INTO employee_roles SELECT e.id, r.id FROM employees e, roles r
                WHERE e.code = '%s' AND r.code = 'SERVER'
                """.formatted(code));
        return Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = '" + code + "'"));
    }

    private long createSwap(long sender, long recipient, String date) throws Exception {
        long assignment = Long.parseLong(ownerValue("SELECT assign_shift(%d, '%s', 'S')".formatted(sender, date)));
        String body = mvc.perform(post("/api/me/swaps").header("Authorization",
                                token(ownerValue("SELECT username FROM employees WHERE id = " + sender)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assignmentId": %d, "swapWithEmployeeId": %d}
                                """.formatted(assignment, recipient)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }
}

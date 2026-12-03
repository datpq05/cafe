package com.artisan.cafe;

import com.artisan.cafe.service.CustomerMailSender;
import java.util.regex.Pattern;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.test.context.support.WithMockUser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PosCustomerRegistrationTests extends IntegrationTestBase {
    @MockitoBean CustomerMailSender mail;

    private long create(String phone, String email) throws Exception {
        // IP riêng cho lớp test: hạn mức mã theo IP (20/giờ) không bị cộng dồn từ các lớp test khác dùng 127.0.0.1
        String body = mvc.perform(post("/api/pos/customers").header("Authorization", token("chu"))
                .with(request -> { request.setRemoteAddr("192.0.2.97"); return request; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"fullName\":\"Khách quầy\",\"email\":" +
                        (email == null ? "null" : "\"" + email + "\"") + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).path("id").asLong();
    }

    private String code() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mail).send(anyString(), anyString(), text.capture(), anyString());
        var match = Pattern.compile("\\b\\d{6}\\b").matcher(text.getValue());
        assertThat(match.find()).isTrue();
        return match.group();
    }

    private void activate(String phone, String code) throws Exception {
        mvc.perform(post("/api/customer/auth/activate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\",\"password\":\"matkhau123\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void verifyCodeAtCounterSendsFreshCodeForCustomerToSetPassword() throws Exception {
        String phone = "0977111091";
        long id = create(phone, "counter91@example.com");
        String firstCode = code();
        reset(mail);
        String wrongCode = firstCode.equals("000000") ? "000001" : "000000";
        mvc.perform(post("/api/pos/customers/{id}/activation/verify", id).header("Authorization", token("chu"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + wrongCode + "\"}"))
                .andExpect(status().is4xxClientError());
        verifyNoInteractions(mail);
        mvc.perform(post("/api/pos/customers/{id}/activation/verify", id).header("Authorization", token("chu"))
                        .with(request -> { request.setRemoteAddr("192.0.2.97"); return request; })
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + firstCode + "\"}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.sent").value(true));
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(mail).send(anyString(), anyString(), content.capture(), anyString());
        var link = Pattern.compile("#phone=[^&]+&token=([A-Za-z0-9_-]{43})").matcher(content.getValue());
        assertThat(link.find()).isTrue();
        assertThat(content.getValue()).doesNotContain("Mã xác thực của bạn");
        String token = link.group(1);
        assertThat(ownerValue("SELECT (password_hash IS NULL)::text FROM customers WHERE id=" + id)).isEqualTo("true");
        assertThat(ownerValue("SELECT count(*) FROM otp_codes WHERE phone='" + phone + "' AND consumed_at IS NOT NULL")).isEqualTo("1");
        String invalidToken = token.equals("A".repeat(43)) ? "B".repeat(43) : "A".repeat(43);
        mvc.perform(post("/api/customer/auth/activate-link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"token\":\"" + invalidToken + "\",\"password\":\"matkhau123\"}"))
                .andExpect(status().is4xxClientError());
        String payload = "{\"phone\":\"" + phone + "\",\"token\":\"" + token + "\",\"password\":\"matkhau123\"}";
        mvc.perform(post("/api/customer/auth/activate-link").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());
        mvc.perform(post("/api/customer/auth/activate-link").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void expiredActivationLinkIsRejected() throws Exception {
        String phone = "0977111092";
        long id = create(phone, "counter92@example.com");
        String firstCode = code();
        reset(mail);
        mvc.perform(post("/api/pos/customers/{id}/activation/verify", id).header("Authorization", token("chu"))
                        .with(request -> { request.setRemoteAddr("192.0.2.97"); return request; })
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + firstCode + "\"}"))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(mail).send(anyString(), anyString(), content.capture(), anyString());
        var link = Pattern.compile("#phone=[^&]+&token=([A-Za-z0-9_-]{43})").matcher(content.getValue());
        assertThat(link.find()).isTrue();
        owner("UPDATE otp_codes SET expires_at = now() - interval '1 second' WHERE phone='" + phone + "' AND purpose='ACTIVATE_LINK'");
        mvc.perform(post("/api/customer/auth/activate-link").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"token\":\"" + link.group(1) + "\",\"password\":\"matkhau123\"}"))
                .andExpect(status().is4xxClientError());
        assertThat(ownerValue("SELECT (password_hash IS NULL)::text FROM customers WHERE id=" + id)).isEqualTo("true");
    }

    @Test
    void createWithEmailAndActivatePreservesPoints() throws Exception {
        String phone = "0977111001";
        long id = create(phone, "pos1@example.com");
        String otp = code();
        owner("INSERT INTO points_ledger(customer_id,created_by,kind,points,reason) VALUES (" + id
                + ",(SELECT id FROM employees WHERE code='T1'),'ADJUST',17,'test')");
        activate(phone, otp);
        assertThat(ownerValue("SELECT points_balance FROM customers WHERE id=" + id)).isEqualTo("17");
        mvc.perform(post("/api/pos/customers/{id}/activation/resend", id).header("Authorization", token("chu")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CUSTOMER_ALREADY_REGISTERED"));
    }

    @Test
    void noEmailNeedsCounterThenUpdateAndActivate() throws Exception {
        String phone = "0977111002";
        long id = create(phone, null);
        mvc.perform(post("/api/pos/customers/{id}/activation/resend", id).header("Authorization", token("chu")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_REQUIRED"));
        mvc.perform(post("/api/customer/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"fullName\":\"Khách\",\"email\":\"pos2@example.com\",\"password\":\"matkhau123\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CUSTOMER_NEEDS_COUNTER"));
        mvc.perform(put("/api/pos/customers/{id}/email", id).header("Authorization", token("chu"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"pos2@example.com\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registeredByStaff").value(true));
        assertThat(ownerValue("SELECT count(*) FROM audit_log WHERE module='customers' AND record_id='" + id + "'" +
                " AND old_value->>'email' IS NULL AND new_value->>'email'='pos2@example.com' AND employee_id IS NOT NULL")).isEqualTo("1");
        activate(phone, code());
    }

    @Test
    void failedMailKeepsCustomerAndDuplicatePhoneDoesNotOverwrite() throws Exception {
        doThrow(new IllegalStateException()).when(mail).send(anyString(), anyString(), anyString(), anyString());
        String response = mvc.perform(post("/api/pos/customers").header("Authorization", token("chu"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"0977111003\",\"fullName\":\"Khách quầy\",\"email\":\"pos3@example.com\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.activationEmailSent").value(false))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(response).path("id").asLong();
        assertThat(ownerValue("SELECT email FROM customers WHERE id=" + id)).isEqualTo("pos3@example.com");
        mvc.perform(post("/api/pos/customers").header("Authorization", token("chu")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"0977111003\",\"fullName\":\"Khác\",\"email\":\"other@example.com\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fullName").value("Khách quầy"))
                .andExpect(jsonPath("$.email").value("pos3@example.com"));
    }

    @Test
    void customerTokenCannotUsePos() throws Exception {
        mvc.perform(post("/api/pos/customers/1/activation/resend"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "KITCHEN_UPDATE")
    void staffWithoutOrderCreateIsForbidden() throws Exception {
        mvc.perform(post("/api/pos/customers/1/activation/resend"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/pos/customers/1/activation/verify").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"123456\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void resendReturnsMaskedEmail() throws Exception {
        long id = create("0977111004", "pos4@example.com");
        reset(mail);
        mvc.perform(post("/api/pos/customers/{id}/activation/resend", id).header("Authorization", token("chu"))
                        .with(request -> { request.setRemoteAddr("192.0.2.97"); return request; }))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.sent").value(true))
                .andExpect(jsonPath("$.expiresInSeconds").value(600))
                .andExpect(jsonPath("$.maskedEmail").value("po***@example.com"));
        code();
    }

    @Test
    void delayedOldEmailDeliveryDoesNotReplaceNewEmailCode() throws Exception {
        long id = create("0977111005", null);
        CountDownLatch sendingOld = new CountDownLatch(1);
        CountDownLatch releaseOld = new CountDownLatch(1);
        doAnswer(invocation -> {
            if ("old-pos@example.com".equals(invocation.getArgument(0))) {
                sendingOld.countDown();
                assertThat(releaseOld.await(10, TimeUnit.SECONDS)).isTrue();
            }
            return null;
        }).when(mail).send(anyString(), anyString(), anyString(), anyString());
        String auth = token("chu");
        try (var executor = Executors.newSingleThreadExecutor()) {
            var oldRequest = executor.submit(() -> mvc.perform(put("/api/pos/customers/{id}/email", id)
                    .with(request -> { request.setRemoteAddr("192.0.2.95"); return request; })
                    .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"old-pos@example.com\"}")).andExpect(status().isOk()));
            try {
                assertThat(sendingOld.await(10, TimeUnit.SECONDS)).isTrue();
                mvc.perform(put("/api/pos/customers/{id}/email", id).header("Authorization", auth)
                        .with(request -> { request.setRemoteAddr("192.0.2.95"); return request; })
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"new-pos@example.com\"}"))
                        .andExpect(status().isOk());
            } finally {
                releaseOld.countDown();
            }
            oldRequest.get(10, TimeUnit.SECONDS);
        }
        assertThat(ownerValue("SELECT email FROM otp_codes WHERE phone='0977111005' AND purpose='ACTIVATE' "
                + "AND consumed_at IS NULL AND code_hash NOT LIKE 'PENDING:%' ORDER BY id DESC LIMIT 1"))
                .isEqualTo("new-pos@example.com");
    }
}

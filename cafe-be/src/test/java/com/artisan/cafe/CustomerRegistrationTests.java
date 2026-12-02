package com.artisan.cafe;

import com.artisan.cafe.model.Customer;
import com.artisan.cafe.repository.CustomerRepository;
import com.artisan.cafe.service.CustomerMailSender;
import java.sql.DriverManager;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerRegistrationTests extends IntegrationTestBase {
    @MockitoBean CustomerMailSender mail;
    @Autowired CustomerRepository customers;
    @Autowired JwtDecoder jwtDecoder;

    private String register(String phone, String email) {
        return """
                {"phone":"%s","fullName":"Khách mới","email":"%s","password":"matkhau123"}
                """.formatted(phone, email);
    }

    private String code() {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mail).send(anyString(), anyString(), text.capture(), anyString());
        var matcher = Pattern.compile("\\b\\d{6}\\b").matcher(text.getValue());
        assertThat(matcher.find()).isTrue();
        return matcher.group();
    }

    private void send(String path, String body, int statusCode) throws Exception {
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(statusCode));
    }

    private void assertAudit(long customerId, String action) throws Exception {
        assertThat(ownerValue("""
                SELECT count(*) FROM audit_log WHERE action='%s' AND customer_id=%d
                """.formatted(action, customerId))).isEqualTo("1");
        assertThat(ownerValue("""
                SELECT count(*) FROM audit_log WHERE action='%s' AND customer_id=%d
                  AND module='customers' AND record_id='%d' AND employee_id IS NULL
                  AND ip='127.0.0.1'::inet AND created_at IS NOT NULL
                  AND old_value IS NULL AND new_value IS NULL AND device IS NULL
                """.formatted(action, customerId, customerId))).isEqualTo("1");
    }

    @Test
    void registrationAndReset() throws Exception {
        String phone = "0977000001", email = "new-register@example.com";
        send("/api/customer/auth/register", register(phone, email), 202);
        String otp = code();
        send("/api/customer/auth/register/verify", """
                {"phone":"%s","email":"%s","code":"%s"}""".formatted(phone, email, otp), 200);
        assertThat(customers.findByPhone(phone).orElseThrow().getPasswordChangedAt()).isNotNull();
        long customerId = customers.findByPhone(phone).orElseThrow().getId();
        assertAudit(customerId, "CUSTOMER_SELF_REGISTERED");
        String login = mvc.perform(post("/api/customer/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                {"phone":"%s","password":"matkhau123"}""".formatted(phone)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String oldToken = json.readTree(login).get("accessToken").asString();
        long issuedSecond = jwtDecoder.decode(oldToken).getIssuedAt().getEpochSecond();
        // Same-second password changes must not reject a token, even with later fractional time.
        owner("UPDATE customers SET password_changed_at = to_timestamp(" + issuedSecond + ") + interval '900 milliseconds' WHERE phone = '" + phone + "'");
        mvc.perform(get("/api/customer/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isOk());
        send("/api/customer/auth/register", register(phone, email), 409);
        org.mockito.Mockito.reset(mail);
        send("/api/customer/auth/otp", """
                {"phone":"%s","purpose":"RESET_PASSWORD"}""".formatted(phone), 200);
        String resetCode = code();
        long remaining = (issuedSecond + 1) * 1000 - System.currentTimeMillis();
        if (remaining > 0) Thread.sleep(remaining + 10);
        send("/api/customer/auth/password/reset", """
                {"phone":"%s","otp":"%s","newPassword":"matkhaumoi123"}""".formatted(phone, resetCode), 200);
        assertAudit(customerId, "CUSTOMER_PASSWORD_RESET");
        mvc.perform(get("/api/customer/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());
        String newLogin = mvc.perform(post("/api/customer/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                {"phone":"%s","password":"matkhaumoi123"}""".formatted(phone)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String newToken = json.readTree(newLogin).get("accessToken").asString();
        mvc.perform(get("/api/customer/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());
    }

    @Test
    void wrongCodeFiveTimesAndExpiry() throws Exception {
        String phone = "0977000002", email = "wrong-register@example.com";
        send("/api/customer/auth/register", register(phone, email), 202);
        String otp = code();
        String wrong = otp.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) send("/api/customer/auth/register/verify", """
                {"phone":"%s","email":"%s","code":"%s"}""".formatted(phone, email, wrong), 400);
        send("/api/customer/auth/register/verify", """
                {"phone":"%s","email":"%s","code":"%s"}""".formatted(phone, email, otp), 400);
        send("/api/customer/auth/register", register(phone, email), 202);
        owner("UPDATE otp_codes SET expires_at = now() - interval '1 second' WHERE phone = '" + phone + "'");
        send("/api/customer/auth/register/verify", """
                {"phone":"%s","email":"%s","code":"%s"}""".formatted(phone, email, otp), 400);
    }

    @Test
    void counterAccountsRejectMismatchedOrMissingEmailAndDuplicateEmail() throws Exception {
        owner("""
                INSERT INTO customers (phone, full_name, email, registered_by)
                VALUES ('0977000003', 'Quầy', 'counter@example.com', (SELECT id FROM employees WHERE code='T1')),
                       ('0977000004', 'Quầy', NULL, (SELECT id FROM employees WHERE code='T1'))""");
        mvc.perform(post("/api/customer/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(register("0977000003", "stranger@example.com")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CUSTOMER_EMAIL_MISMATCH"));
        mvc.perform(post("/api/customer/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(register("0977000004", "stranger@example.com")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CUSTOMER_NEEDS_COUNTER"));
        mvc.perform(post("/api/customer/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(register("0977000005", "COUNTER@example.com")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_IN_USE"));
    }

    @Test
    void legacyCustomerCannotBeClaimedByAnotherEmail() throws Exception {
        owner("INSERT INTO customers (phone, full_name, email) VALUES ('0977000091', 'Khách cũ', 'legacy@example.com')");
        mvc.perform(post("/api/customer/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(register("0977000091", "stranger@example.com")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CUSTOMER_EMAIL_MISMATCH"));
    }

    @Test
    void wrongRegistrationEmailCountsAgainstChallenge() throws Exception {
        String phone = "0977000092", email = "actual@example.com";
        send("/api/customer/auth/register", register(phone, email), 202);
        String otp = code();
        for (int i = 0; i < 5; i++) {
            send("/api/customer/auth/register/verify", """
                    {"phone":"%s","email":"other@example.com","code":"%s"}""".formatted(phone, otp), 400);
        }
        send("/api/customer/auth/register/verify", """
                {"phone":"%s","email":"%s","code":"%s"}""".formatted(phone, email, otp), 400);
    }

    @Test
    void emailTakenAfterSendingDoesNotConsumeCode() throws Exception {
        String phone = "0977000093", email = "taken-after-send@example.com";
        mvc.perform(post("/api/customer/auth/register")
                .with(request -> { request.setRemoteAddr("192.0.2.94"); return request; })
                .contentType(MediaType.APPLICATION_JSON).content(register(phone, email)))
                .andExpect(status().isAccepted());
        String otp = code();
        owner("INSERT INTO customers(phone, full_name, email) VALUES ('0977000094','Khác','" + email + "')");
        mvc.perform(post("/api/customer/auth/register/verify").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"phone":"%s","email":"%s","code":"%s"}""".formatted(phone, email, otp)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_IN_USE"));
        assertThat(ownerValue("SELECT consumed_at IS NULL FROM otp_codes WHERE phone='" + phone + "'")).isEqualTo("t");
        owner("UPDATE customers SET email=NULL WHERE phone='0977000094'");
        send("/api/customer/auth/register/verify", """
                {"phone":"%s","email":"%s","code":"%s"}""".formatted(phone, email, otp), 200);
    }

    @Test
    void activationPreservesCustomer() throws Exception {
        Customer customer = new Customer();
        customer.setPhone("0977000006");
        customer.setFullName("Khách quầy");
        customer.setEmail("activate@example.com");
        customer.setRegisteredBy(Long.valueOf(ownerValue("SELECT id FROM employees WHERE code='T1'")));
        customer = customers.saveAndFlush(customer);
        String hash = encoder.encode("123456").replace("'", "''");
        owner("INSERT INTO otp_codes(phone,email,code_hash,purpose,expires_at) VALUES ('0977000006','activate@example.com','"
                + hash + "','ACTIVATE',now() + interval '10 minutes')");
        mvc.perform(post("/api/customer/auth/activate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"0977000006\",\"code\":\"123456\",\"password\":\"matkhau123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.customer.id").value(customer.getId()));
        assertThat(customers.findById(customer.getId()).orElseThrow().getEmailVerifiedAt()).isNotNull();
        assertThat(customers.findById(customer.getId()).orElseThrow().getPasswordChangedAt()).isNotNull();
        assertAudit(customer.getId(), "CUSTOMER_ACTIVATED");
    }

    @Test
    void selfServiceAuditRejectsUnknownActionAndDirectInsert() throws Exception {
        try (var connection = DriverManager.getConnection(DB.getJdbcUrl(), "cafe_be_app", "app-test");
             var statement = connection.createStatement()) {
            assertThatThrownBy(() -> statement.execute("SELECT log_customer_self_service(NULL, 'UNKNOWN', '')"))
                    .isInstanceOf(java.sql.SQLException.class).hasMessageContaining("Invalid customer self-service audit action");
            assertThatThrownBy(() -> statement.execute("INSERT INTO audit_log(action, module) VALUES ('X', 'customers')"))
                    .isInstanceOf(java.sql.SQLException.class).hasMessageContaining("permission denied");
        }
    }

    @Test
    void mailFailureInvalidatesCodeAndDoesNotCreateCustomer() throws Exception {
        doThrow(new IllegalStateException("SMTP")).when(mail).send(anyString(), anyString(), anyString(), anyString());
        mvc.perform(post("/api/customer/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(register("0977000007", "fail@example.com")))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("EMAIL_SEND_FAILED"));
        assertThat(customers.findByPhone("0977000007")).isEmpty();
        assertThat(ownerValue("SELECT consumed_at IS NOT NULL FROM otp_codes WHERE phone='0977000007'")).isEqualTo("t");
    }

    @Test
    void failedResendKeepsPreviouslyDeliveredCodeValid() throws Exception {
        String phone = "0977000088", email = "resend-failure@example.com";
        send("/api/customer/auth/register", register(phone, email), 202);
        String otp = code();
        doThrow(new IllegalStateException("SMTP")).when(mail).send(anyString(), anyString(), anyString(), anyString());
        send("/api/customer/auth/register", register(phone, email), 502);
        send("/api/customer/auth/register/verify", """
                {"phone":"%s","email":"%s","code":"%s"}""".formatted(phone, email, otp), 200);
    }

    @Test
    void limitsTwentyCodesPerIpAcrossDifferentPhonesAndEmails() throws Exception {
        for (int i = 0; i < 21; i++) {
            String phone = "0968%06d".formatted(i);
            String email = "ip-limit-%d@example.com".formatted(i);
            var result = mvc.perform(post("/api/customer/auth/register")
                    .with(request -> { request.setRemoteAddr("192.0.2.123"); return request; })
                    .contentType(MediaType.APPLICATION_JSON).content(register(phone, email)));
            if (i < 20) result.andExpect(status().isAccepted());
            else result.andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("OTP_RATE_LIMITED"));
        }
    }
}

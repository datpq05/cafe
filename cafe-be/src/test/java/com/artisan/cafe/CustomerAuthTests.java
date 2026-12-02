package com.artisan.cafe;

import com.artisan.cafe.service.CustomerMailSender;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import org.mockito.ArgumentCaptor;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("dev")
@ExtendWith(OutputCaptureExtension.class)
class CustomerAuthTests extends IntegrationTestBase {
    @MockitoBean
    CustomerMailSender mailSender;

    private static final Pattern OTP_LOG = Pattern.compile("OTP \\[(\\w+)] cho ([0-9]+): (\\d{6})");

    private String lastOtp(CapturedOutput output, String phone) {
        Matcher m = OTP_LOG.matcher(output.getAll());
        String found = null;
        while (m.find()) {
            if (phone.equals(m.group(2))) {
                found = m.group(3);
            }
        }
        assertThat(found).as("OTP logged for " + phone).isNotNull();
        return found;
    }

    @Test
    void dangNhapOtpGioiHanTanSuatSai5LanVaKhongDungLaiDuoc(CapturedOutput output) throws Exception {
        String phoneNew = "0988000111";
        String phoneExisting = "0988000112";
        owner("INSERT INTO customers (full_name, phone) VALUES ('Khách Cũ', '" + phoneExisting + "')");

        // 1. Phản hồi xin OTP giống nhau dù số mới hay đã tồn tại
        String resNew = mvc.perform(post("/api/customer/auth/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneNew + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String resExisting = mvc.perform(post("/api/customer/auth/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneExisting + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(resNew).isEqualTo(resExisting);

        // 2. Sai OTP 5 lần -> bị từ chối dù sau đó nhập đúng
        String validOtp = lastOtp(output, phoneNew);
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/customer/auth/otp/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"phone\": \"" + phoneNew + "\", \"otp\": \"000000\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("OTP_INVALID"));
        }
        mvc.perform(post("/api/customer/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneNew + "\", \"otp\": \"" + validOtp + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OTP_INVALID"));

        // 3. Tối đa 3 mã mỗi 10 phút -> lần 2, 3 OK; lần 4 -> 429 OTP_RATE_LIMITED
        mvc.perform(post("/api/customer/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\": \"" + phoneNew + "\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/customer/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\": \"" + phoneNew + "\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/customer/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\": \"" + phoneNew + "\"}")).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("OTP_RATE_LIMITED"));

        // 4. OTP đúng -> cấp token CUSTOMER và không dùng lại được
        String otpOk = lastOtp(output, phoneNew);
        String loginBody = mvc.perform(post("/api/customer/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneNew + "\", \"otp\": \"" + otpOk + "\", \"fullName\": \"Khách Mới\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customer.fullName").value("Khách Mới"))
                .andReturn().getResponse().getContentAsString();
        String customerToken = "Bearer " + json.readTree(loginBody).get("accessToken").asString();

        // Không dùng lại OTP đã xác nhận
        mvc.perform(post("/api/customer/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneNew + "\", \"otp\": \"" + otpOk + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OTP_INVALID"));

        // Token khách không gọi được API nhân viên
        mvc.perform(get("/api/admin/employees").header("Authorization", customerToken))
                .andExpect(status().isForbidden());
        // Và nhân viên không gọi được API khách
        mvc.perform(get("/api/customer/me").header("Authorization", token("chu")))
                .andExpect(status().isForbidden());
    }

    @Test
    void hoSoMatKhauKhoaTaiKhoanVaNhanDonDatLai(CapturedOutput output) throws Exception {
        String phoneA = "0988000201";
        String phoneB = "0988000202";
        mvc.perform(post("/api/customer/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\": \"" + phoneA + "\"}")).andExpect(status().isOk());
        String otpA = lastOtp(output, phoneA);
        String resA = mvc.perform(post("/api/customer/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneA + "\", \"otp\": \"" + otpA + "\", \"fullName\": \"Khách A\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String tokenA = "Bearer " + json.readTree(resA).get("accessToken").asString();
        long idA = json.readTree(resA).get("customer").get("id").asLong();

        mvc.perform(post("/api/customer/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\": \"" + phoneB + "\"}")).andExpect(status().isOk());
        String otpB = lastOtp(output, phoneB);
        String resB = mvc.perform(post("/api/customer/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneB + "\", \"otp\": \"" + otpB + "\", \"fullName\": \"Khách B\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String tokenB = "Bearer " + json.readTree(resB).get("accessToken").asString();

        // Cập nhật hồ sơ và đặt mật khẩu
        mvc.perform(patch("/api/customer/me").header("Authorization", tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Nguyễn Khách A\", \"address\": \"Quận 1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.address").value("Quận 1"));

        mvc.perform(put("/api/customer/me/password").header("Authorization", tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\": \"khach-hang-123\"}"))
                .andExpect(status().isOk());
        assertThat(ownerValue("SELECT password_changed_at IS NOT NULL FROM customers WHERE id = " + idA)).isEqualTo("t");

        String newLogin = mvc.perform(post("/api/customer/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneA + "\", \"password\": \"khach-hang-123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        tokenA = "Bearer " + json.readTree(newLogin).get("accessToken").asString();

        // Khách vãng lai đặt đơn web chưa gán khách -> nhận đơn bằng guestToken
        long variantId = Long.parseLong(ownerValue(
                "SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'A1' AND pv.name = 'M'"));
        String guestOrderRes = mvc.perform(post("/api/public/orders")
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "guestPhone": "0999888777", "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(variantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode guestOrder = json.readTree(guestOrderRes);
        String guestToken = guestOrder.get("guestToken").asString();

        String claimRes = mvc.perform(post("/api/customer/orders/claim").header("Authorization", tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guestToken\": \"" + guestToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn().getResponse().getContentAsString();
        long orderId = json.readTree(claimRes).get("id").asLong();
        assertThat(json.readTree(claimRes).path("guestToken").asString()).isNotEqualTo(guestToken);

        // Token cũ hết hiệu lực khi nhận đơn.
        mvc.perform(post("/api/customer/orders/claim").header("Authorization", tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guestToken\": \"" + guestToken + "\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/public/orders/" + guestToken)).andExpect(status().isNotFound());

        // Khách B xem đơn của Khách A -> 404
        mvc.perform(get("/api/customer/orders/" + orderId).header("Authorization", tokenB))
                .andExpect(status().isNotFound());

        // Khách A xem được đơn và đặt lại (reorder)
        mvc.perform(get("/api/customer/orders").header("Authorization", tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(orderId));

        mvc.perform(post("/api/customer/orders/" + orderId + "/reorder").header("Authorization", tokenA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(idA));

        // Quên mật khẩu bằng OTP
        owner("UPDATE customers SET email = 'reset-auth@example.com', email_verified_at = now() WHERE id = " + idA);
        mvc.perform(post("/api/customer/auth/otp").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\": \"" + phoneA + "\", \"purpose\": \"RESET_PASSWORD\"}"))
                .andExpect(status().isOk());
        ArgumentCaptor<String> mailText = ArgumentCaptor.forClass(String.class);
        verify(mailSender).send(anyString(), anyString(), mailText.capture(), anyString());
        Matcher codeMatcher = Pattern.compile("\\b\\d{6}\\b").matcher(mailText.getValue());
        assertThat(codeMatcher.find()).isTrue();
        String resetOtp = codeMatcher.group();
        mvc.perform(post("/api/customer/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneA + "\", \"otp\": \"" + resetOtp + "\", \"newPassword\": \"mat-khau-moi-999\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/customer/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phoneA + "\", \"password\": \"mat-khau-moi-999\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void registerAndLoginMatchAndClaimGuestOrdersByPhone() throws Exception {
        String phone = "0988777666";
        String otherPhone = "0988777555";
        long variantId = Long.parseLong(ownerValue(
                "SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'A1' AND pv.name = 'M'"));

        // 1. Khách vãng lai đặt 1 đơn đã hoàn thành và 1 đơn đang chờ cùng SĐT, cộng 1 đơn SĐT khác
        String completedRes = mvc.perform(post("/api/public/orders")
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "guestPhone": "%s", "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(phone, variantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long completedId = Long.parseLong(ownerValue("SELECT id FROM orders WHERE guest_token = '"
                + json.readTree(completedRes).path("guestToken").asString() + "'"));
        String staff = token("quanly");
        long total = Long.parseLong(ownerValue("SELECT total FROM orders WHERE id = " + completedId));
        mvc.perform(post("/api/pos/orders/" + completedId + "/payments").header("Authorization", staff)
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CARD\",\"amount\":" + total + "}"))
                .andExpect(status().isCreated());
        for (String step : new String[]{"confirm", "start", "ready", "complete"}) {
            mvc.perform(post("/api/pos/orders/" + completedId + "/" + step).header("Authorization", staff))
                    .andExpect(status().isOk());
        }

        String openRes = mvc.perform(post("/api/public/orders")
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "guestPhone": "%s", "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(phone, variantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long openId = Long.parseLong(ownerValue("SELECT id FROM orders WHERE guest_token = '"
                + json.readTree(openRes).path("guestToken").asString() + "'"));

        String otherRes = mvc.perform(post("/api/public/orders")
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "guestPhone": "%s", "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(otherPhone, variantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long otherId = Long.parseLong(ownerValue("SELECT id FROM orders WHERE guest_token = '"
                + json.readTree(otherRes).path("guestToken").asString() + "'"));

        // 2. Đăng ký thành công bằng SĐT đó -> tự gắn đơn đang mở và truy xuất được cả 2 đơn qua SĐT
        mvc.perform(post("/api/customer/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone": "%s", "fullName": "Khách SĐT", "email": "sdt-claim@example.com", "password": "mat-khau-123"}
                                """.formatted(phone)))
                .andExpect(status().isAccepted());
        ArgumentCaptor<String> mailText = ArgumentCaptor.forClass(String.class);
        verify(mailSender).send(anyString(), anyString(), mailText.capture(), anyString());
        Matcher codeMatcher = Pattern.compile("\\b\\d{6}\\b").matcher(mailText.getValue());
        assertThat(codeMatcher.find()).isTrue();
        String verifyRes = mvc.perform(post("/api/customer/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone": "%s", "email": "sdt-claim@example.com", "code": "%s"}
                                """.formatted(phone, codeMatcher.group())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String customerToken = "Bearer " + json.readTree(verifyRes).get("accessToken").asString();
        long customerId = json.readTree(verifyRes).get("customer").get("id").asLong();

        assertThat(ownerValue("SELECT customer_id FROM orders WHERE id = " + openId)).isEqualTo(Long.toString(customerId));
        assertThat(ownerValue("SELECT customer_id FROM orders WHERE id = " + completedId)).isNull();
        assertThat(ownerValue("SELECT customer_id FROM orders WHERE id = " + otherId)).isNull();

        mvc.perform(get("/api/customer/orders").header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(openId))
                .andExpect(jsonPath("$[1].id").value(completedId));
        mvc.perform(get("/api/customer/orders/" + completedId).header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(completedId));
        mvc.perform(get("/api/customer/orders/" + otherId).header("Authorization", customerToken))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/customer/orders/" + completedId + "/reorder").header("Authorization", customerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(customerId));

        // 3. Đặt thêm 1 đơn vãng lai khi đã đăng xuất -> đăng nhập lại tự gắn đơn vào tài khoản
        String lateRes = mvc.perform(post("/api/public/orders")
                        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "guestPhone": "%s", "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(phone, variantId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long lateId = Long.parseLong(ownerValue("SELECT id FROM orders WHERE guest_token = '"
                + json.readTree(lateRes).path("guestToken").asString() + "'"));
        assertThat(ownerValue("SELECT customer_id FROM orders WHERE id = " + lateId)).isNull();

        mvc.perform(post("/api/customer/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"" + phone + "\", \"password\": \"mat-khau-123\"}"))
                .andExpect(status().isOk());
        assertThat(ownerValue("SELECT customer_id FROM orders WHERE id = " + lateId)).isEqualTo(Long.toString(customerId));
    }
}

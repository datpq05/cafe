package com.artisan.cafe;

import com.artisan.cafe.common.enums.JwtType;
import com.artisan.cafe.configuration.CustomerAuthentication;
import com.artisan.cafe.configuration.WebSocketConfig;
import com.artisan.cafe.service.impl.ExpiringVoucherNotificationJob;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerEngagementTests extends IntegrationTestBase {

    @Autowired
    JwtEncoder jwtEncoder;
    @Autowired
    WebSocketConfig webSocketConfig;
    @Autowired
    ExpiringVoucherNotificationJob expiringVoucherJob;

    private String customerBearer(long customerId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("cafe-be")
                .subject(Long.toString(customerId))
                .claim(JwtType.CLAIM, JwtType.CUSTOMER.name())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600))
                .build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    @Test
    void yeuThichThongBaoDonVaDanhGiaMon() throws Exception {
        String thuNgan = token("quanly");
        String chu = token("chu");
        long productA1 = Long.parseLong(ownerValue("SELECT id FROM products WHERE sku = 'A1'"));
        long productB1 = Long.parseLong(ownerValue("SELECT id FROM products WHERE sku = 'B1'"));
        long latteM = Long.parseLong(ownerValue(
                "SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'A1' AND pv.name = 'M'"));

        owner("INSERT INTO customers (full_name, phone) VALUES ('Khách Tương Tác', '0955111222')");
        long cid = Long.parseLong(ownerValue("SELECT id FROM customers WHERE phone = '0955111222'"));
        String cToken = customerBearer(cid);

        // 1. Yêu thích 2 lần -> chỉ một bản ghi; xóa hoạt động
        mvc.perform(put("/api/customer/favorites/" + productA1).header("Authorization", cToken))
                .andExpect(status().isOk());
        mvc.perform(put("/api/customer/favorites/" + productA1).header("Authorization", cToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/customer/favorites").header("Authorization", cToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(delete("/api/customer/favorites/" + productA1).header("Authorization", cToken))
                .andExpect(status().isNoContent());

        // 2. Tạo đơn cho khách và thu tiền -> tạo thông báo qua từng bước
        String ordBody = mvc.perform(post("/api/pos/orders").header("Authorization", thuNgan)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "customerId": %d, "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(cid, latteM)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long orderId = json.readTree(ordBody).get("id").asLong();

        // Đánh giá trước khi hoàn thành -> 409 REVIEW_NOT_ELIGIBLE
        mvc.perform(post("/api/customer/reviews").header("Authorization", cToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": %d, "productId": %d, "rating": 5, "comment": "Rất ngon"}
                                """.formatted(orderId, productA1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REVIEW_NOT_ELIGIBLE"));

        // Thu tiền + confirm + start + ready + complete
        mvc.perform(post("/api/pos/orders/" + orderId + "/payments").header("Authorization", thuNgan)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"method": "CARD", "amount": 55000}
                                """))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/pos/orders/" + orderId + "/confirm").header("Authorization", thuNgan))
                .andExpect(status().isOk());
        mvc.perform(post("/api/pos/orders/" + orderId + "/start").header("Authorization", thuNgan))
                .andExpect(status().isOk());
        mvc.perform(post("/api/pos/orders/" + orderId + "/ready").header("Authorization", thuNgan))
                .andExpect(status().isOk());
        mvc.perform(post("/api/pos/orders/" + orderId + "/complete").header("Authorization", thuNgan))
                .andExpect(status().isOk());

        // Kiểm tra thông báo (PAYMENT + CONFIRMED + PREPARING + READY + LOYALTY = 5 thông báo)
        mvc.perform(get("/api/customer/notifications").header("Authorization", cToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mvc.perform(post("/api/customer/notifications/read").header("Authorization", cToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        assertThat(ownerValue("SELECT count(*) FROM notifications WHERE customer_id = " + cid + " AND read_at IS NULL"))
                .isEqualTo("0");

        // 3. Đánh giá món chưa mua (B1) -> 409; món đã mua (A1) -> 201; lần hai -> 409
        mvc.perform(post("/api/customer/reviews").header("Authorization", cToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": %d, "productId": %d, "rating": 5}
                                """.formatted(orderId, productB1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REVIEW_NOT_ELIGIBLE"));

        mvc.perform(post("/api/customer/reviews").header("Authorization", cToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": %d, "productId": %d, "rating": 5, "comment": "Rất ngon"}
                                """.formatted(orderId, productA1)))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/customer/reviews").header("Authorization", cToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId": %d, "productId": %d, "rating": 4}
                                """.formatted(orderId, productA1)))
                .andExpect(status().isConflict());

        // 4. Thông báo phiếu quà sắp hết hạn (3 ngày)
        mvc.perform(post("/api/admin/rewards").header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Quà sắp hết hạn", "kind": "VOUCHER", "pointsCost": 1, "value": 5000, "validDays": 2}
                                """))
                .andExpect(status().isCreated());
        long rewardId = Long.parseLong(ownerValue("SELECT max(id) FROM rewards WHERE name = 'Quà sắp hết hạn'"));
        mvc.perform(post("/api/customer/rewards/" + rewardId + "/redeem").header("Authorization", cToken))
                .andExpect(status().isCreated());
        expiringVoucherJob.run();
        assertThat(ownerValue("SELECT count(*) FROM notifications WHERE customer_id = " + cid + " AND kind = 'VOUCHER'"))
                .isEqualTo("1");

        // 5. Kênh WebSocket riêng của khách: nghe đúng /topic/customer/{id}, chặn khách khác và kênh staff
        StompHeaderAccessor okSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        okSub.setUser(new CustomerAuthentication(cid));
        okSub.setDestination("/topic/customer/" + cid);
        webSocketConfig.authorize(okSub);

        StompHeaderAccessor wrongCustomerSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        wrongCustomerSub.setUser(new CustomerAuthentication(cid));
        wrongCustomerSub.setDestination("/topic/customer/" + (cid + 999));
        assertThatThrownBy(() -> webSocketConfig.authorize(wrongCustomerSub))
                .isInstanceOf(AccessDeniedException.class);

        StompHeaderAccessor staffTopicSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        staffTopicSub.setUser(new CustomerAuthentication(cid));
        staffTopicSub.setDestination("/topic/staff/orders");
        assertThatThrownBy(() -> webSocketConfig.authorize(staffTopicSub))
                .isInstanceOf(AccessDeniedException.class);
    }
}

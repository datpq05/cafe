package com.artisan.cafe;

import com.artisan.cafe.common.enums.JwtType;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LoyaltyTests extends IntegrationTestBase {

    @Autowired
    JwtEncoder jwtEncoder;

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
    void tichDiemDoiQuaDungPhieuHuyDonVaDieuChinhDiem() throws Exception {
        String chu = token("chu");
        String thuNgan = token("quanly");
        long latteM = Long.parseLong(ownerValue(
                "SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'A1' AND pv.name = 'M'"));

        owner("INSERT INTO customers (full_name, phone) VALUES ('Khách Điểm', '0966555444')");
        long cid = Long.parseLong(ownerValue("SELECT id FROM customers WHERE phone = '0966555444'"));
        String cToken = customerBearer(cid);

        // 1. Hoàn thành đơn 110.000đ và đã trả -> cộng đúng 11 điểm
        long orderId = Long.parseLong(ownerValue("""
                INSERT INTO orders (channel, source, customer_id) VALUES ('TAKEAWAY', 'POS', %d) RETURNING id
                """.formatted(cid)));
        owner("INSERT INTO order_items (order_id, variant_id, quantity) VALUES (" + orderId + ", " + latteM + ", 2)");
        owner("UPDATE orders SET status = 'CONFIRMED' WHERE id = " + orderId);
        owner("UPDATE orders SET status = 'PREPARING' WHERE id = " + orderId);
        owner("UPDATE orders SET status = 'READY' WHERE id = " + orderId);
        owner("INSERT INTO payments (order_id, method, amount, status) SELECT id, 'BANK_QR', total, 'PAID' FROM orders WHERE id = " + orderId);
        owner("UPDATE orders SET status = 'COMPLETED' WHERE id = " + orderId);

        mvc.perform(get("/api/customer/loyalty").header("Authorization", cToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsBalance").value(11))
                .andExpect(jsonPath("$.totalSpent").value(110000))
                .andExpect(jsonPath("$.currentTier.code").value("BRONZE"))
                .andExpect(jsonPath("$.nextTier.code").value("SILVER"));

        // 2. Tạo phần thưởng 300 điểm và 200 điểm
        String r300Res = mvc.perform(post("/api/admin/rewards")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Phiếu 30k", "kind": "VOUCHER", "pointsCost": 300, "value": 30000, "validDays": 30}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long r300Id = json.readTree(r300Res).get("id").asLong();

        String r200Res = mvc.perform(post("/api/admin/rewards")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Phiếu 20k", "kind": "VOUCHER", "pointsCost": 200, "value": 20000, "validDays": 30}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long r200Id = json.readTree(r200Res).get("id").asLong();

        // Quản lý điều chỉnh điểm: thiếu lý do -> 400
        mvc.perform(post("/api/admin/customers/" + cid + "/points")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\": 229, \"reason\": \"\"}"))
                .andExpect(status().isBadRequest());

        // Điều chỉnh +229 điểm -> tổng = 240 điểm
        mvc.perform(post("/api/admin/customers/" + cid + "/points")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\": 229, \"reason\": \"Bù điểm khai trương\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsBalance").value(240));

        // 3. Có 240 điểm, đổi quà 300 điểm -> 409 POINTS_INSUFFICIENT
        mvc.perform(post("/api/customer/rewards/" + r300Id + "/redeem").header("Authorization", cToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("POINTS_INSUFFICIENT"));

        // Đổi quà 200 điểm -> thành công, còn 40 điểm
        String voucherRes = mvc.perform(post("/api/customer/rewards/" + r200Id + "/redeem").header("Authorization", cToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rewardValue").value(20000))
                .andReturn().getResponse().getContentAsString();
        String voucherCode = json.readTree(voucherRes).get("code").asString();

        mvc.perform(get("/api/customer/loyalty").header("Authorization", cToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsBalance").value(40));

        // 4. Dùng phiếu quà trên đơn mới rồi hủy đơn -> phiếu trả lại
        String ordRes = mvc.perform(post("/api/public/orders")
                        .header("Authorization", cToken)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(latteM)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String guestToken = json.readTree(ordRes).get("guestToken").asString();
        long newOrderId = Long.parseLong(ownerValue("SELECT id FROM orders WHERE guest_token = '" + guestToken + "'::uuid"));

        mvc.perform(post("/api/public/orders/" + guestToken + "/voucher")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"" + voucherCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(20000))
                .andExpect(jsonPath("$.total").value(35000));

        mvc.perform(post("/api/pos/orders/" + newOrderId + "/cancel")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"Khách đổi ý\"}"))
                .andExpect(status().isOk());

        assertThat(ownerValue("SELECT used_at IS NULL FROM reward_redemptions WHERE code = '" + voucherCode + "'::uuid"))
                .isEqualTo("t");

        // 5. Quản trị hạng thành viên & lịch sử điểm
        mvc.perform(get("/api/admin/tiers").header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[2].code").value("GOLD"));
        mvc.perform(put("/api/admin/tiers")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tiers": [{"code": "GOLD", "name": "Vàng", "minSpent": 2500000, "discountPercent": 5}]}
                                """))
                .andExpect(status().isOk());

        mvc.perform(get("/api/customer/loyalty/history").header("Authorization", cToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/api/customer/vouchers").header("Authorization", cToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }
}

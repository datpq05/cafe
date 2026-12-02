package com.artisan.cafe;

import com.artisan.cafe.common.enums.JwtType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CustomerCanvasTests extends IntegrationTestBase {
    @Autowired JwtEncoder jwtEncoder;

    private long customer() throws Exception {
        String phone = "b6-" + UUID.randomUUID().toString().substring(0, 8);
        owner("INSERT INTO customers (full_name, phone) VALUES ('B6', '" + phone + "')");
        return Long.parseLong(ownerValue("SELECT id FROM customers WHERE phone = '" + phone + "'"));
    }

    private String bearer(long id) {
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("cafe-be").subject(Long.toString(id))
                        .claim(JwtType.CLAIM, JwtType.CUSTOMER.name()).issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(3600)).build())).getTokenValue();
    }

    @Test
    void customerOrderHistoryIncludesRedeemedPointsDiscount() throws Exception {
        long id = customer();
        long employee = Long.parseLong(ownerValue("SELECT id FROM employees LIMIT 1"));
        owner("INSERT INTO points_ledger (customer_id, created_by, kind, points, reason) VALUES ("
                + id + ", " + employee + ", 'ADJUST', 50, 'R2 test')");
        long variant = Long.parseLong(ownerValue("""
                SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id
                WHERE p.sku = 'A1' AND pv.name = 'M'"""));
        String body = mvc.perform(post("/api/public/orders").header("Authorization", bearer(id))
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"channel":"TAKEAWAY","points":50,"items":[{"variantId":%d,"quantity":1}]}
                        """.formatted(variant))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String guestToken = json.readTree(body).path("guestToken").asString();
        long orderId = Long.parseLong(ownerValue("SELECT id FROM orders WHERE guest_token = '" + guestToken + "'"));
        long discount = Long.parseLong(ownerValue("SELECT points_discount FROM orders WHERE id = " + orderId));
        assertThat(discount).isPositive();
        mvc.perform(get("/api/customer/orders/" + orderId).header("Authorization", bearer(id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pointsDiscount").value(discount));
        mvc.perform(get("/api/customer/orders").header("Authorization", bearer(id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].pointsDiscount").value(discount));
        mvc.perform(get("/api/customer/orders/" + orderId).header("Authorization", bearer(customer())))
                .andExpect(status().isNotFound());
    }

    @Test
    void profileBirthdayPasswordAndUnreadCountArePrivateAndValidated() throws Exception {
        long id = customer(), other = customer();
        String auth = bearer(id);
        owner("INSERT INTO notifications (customer_id, kind, title, body) VALUES (" + id
                + ", 'LOYALTY', 'B6', 'test'), (" + other + ", 'LOYALTY', 'B6', 'test')");
        mvc.perform(get("/api/customer/me").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.unreadNotificationCount").value(1));
        mvc.perform(get("/api/customer/me")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/customer/me").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fullName":"B6","birthday":"2000-01-01","companyName":"B6 Co",
                         "taxCode":"1234567890","invoiceEmail":"invoice@example.com","address":"HCM"}
                        """)).andExpect(status().isOk()).andExpect(jsonPath("$.birthday").value("2000-01-01"))
                .andExpect(jsonPath("$.invoiceEmail").value("invoice@example.com"));
        mvc.perform(patch("/api/customer/me").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"B6\",\"birthday\":\"" + LocalDate.now().plusDays(2) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/customer/me").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"B6\",\"invoiceEmail\":\"invalid\"}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/customer/me/password").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"newPassword\":\"password-b6-one\"}")).andExpect(status().isOk());
        for (String body : new String[]{"{\"newPassword\":\"password-b6-two\"}",
                "{\"currentPassword\":\"wrong\",\"newPassword\":\"password-b6-two\"}"}) {
            mvc.perform(put("/api/customer/me/password").header("Authorization", auth)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        mvc.perform(put("/api/customer/me/password").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"password-b6-one\",\"newPassword\":\"password-b6-two\"}"))
                .andExpect(status().isOk());
        assertThat(ownerValue("SELECT password_hash FROM customers WHERE id = " + other)).isNull();
    }

    @Test
    void customerOrdersExposeOnlyOwnTokenAndTrackingHasSanitizedTimelineAndEstimates() throws Exception {
        long id = customer(), other = customer();
        long variant = Long.parseLong(ownerValue("""
                SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id
                WHERE p.sku = 'A1' AND pv.name = 'M'"""));
        String body = mvc.perform(post("/api/public/orders").header("Authorization", bearer(id))
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"channel":"TAKEAWAY","cupName":"B6 Cup","items":[{"variantId":%d,"quantity":1}]}
                        """.formatted(variant))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.cupName").value("B6 Cup")).andExpect(jsonPath("$.timeline[0].status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String guestToken = json.readTree(body).path("guestToken").asString();
        long orderId = Long.parseLong(ownerValue("SELECT id FROM orders WHERE guest_token = '" + guestToken + "'"));
        mvc.perform(get("/api/customer/orders/" + orderId).header("Authorization", bearer(id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.guestToken").value(guestToken))
                .andExpect(jsonPath("$.pointsDiscount").value(0));
        mvc.perform(get("/api/customer/orders").header("Authorization", bearer(id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].guestToken").value(guestToken));
        mvc.perform(get("/api/customer/orders/" + orderId).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/customer/orders").header("Authorization", bearer(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/public/orders/" + guestToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedPoints").value(5))
                .andExpect(jsonPath("$.timeline[0].changedAt").exists())
                .andExpect(jsonPath("$.timeline[0].changedById").doesNotExist());
        mvc.perform(get("/api/public/orders/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(post("/api/public/orders").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"channel":"TAKEAWAY","pickupAt":"2020-01-01T12:00:00+07:00",
                         "items":[{"variantId":%d,"quantity":1}]}
                        """.formatted(variant))).andExpect(status().isBadRequest());
        String staff = token("quanly");
        mvc.perform(post("/api/pos/orders/" + orderId + "/payments").header("Authorization", staff)
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"method\":\"CARD\",\"amount\":55000}")).andExpect(status().isCreated());
        mvc.perform(post("/api/pos/orders/" + orderId + "/confirm").header("Authorization", staff))
                .andExpect(status().isOk());
        String pickup = java.time.OffsetDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                .plusDays(1).withHour(12).withMinute(0).withSecond(0).withNano(0).toString();
        String scheduled = mvc.perform(post("/api/public/orders")
                .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"channel":"TAKEAWAY","cupName":"Later","guestPhone":"0900000002","pickupAt":"%s",
                         "items":[{"variantId":%d,"quantity":1}]}
                        """.formatted(pickup, variant))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.pickupAt").exists()).andExpect(jsonPath("$.estimatedPoints").value(0))
                .andReturn().getResponse().getContentAsString();
        var scheduledJson = json.readTree(scheduled);
        long scheduledId = Long.parseLong(ownerValue("SELECT id FROM orders WHERE guest_token = '"
                + scheduledJson.path("guestToken").asString() + "'"));
        long ahead = Long.parseLong(ownerValue("SELECT count(*) FROM orders WHERE business_date = business_date() "
                + "AND status IN ('CONFIRMED','PREPARING') AND id < " + scheduledId));
        long prep = Long.parseLong(ownerValue("SELECT value #>> '{}' FROM settings WHERE key = 'order.prep_minutes'"));
        assertThat(scheduledJson.path("ordersAhead").asLong()).isEqualTo(ahead).isPositive();
        assertThat(scheduledJson.path("estimatedWaitMinutes").asLong()).isEqualTo(ahead * prep);
        mvc.perform(post("/api/public/orders").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"channel":"TAKEAWAY","pickupAt":"%s","items":[{"variantId":%d,"quantity":1}]}
                        """.formatted(pickup.replace("12:00", "23:00"), variant))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/pos/kitchen").header("Authorization", staff)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.orderId == " + orderId + ")].cupName").value(org.hamcrest.Matchers.hasItem("B6 Cup")));
        mvc.perform(get("/api/pos/orders/" + orderId).header("Authorization", staff))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cupName").value("B6 Cup"))
                .andExpect(jsonPath("$.guestToken").isEmpty());
        for (String step : new String[]{"start", "ready", "complete"}) {
            mvc.perform(post("/api/pos/orders/" + orderId + "/" + step).header("Authorization", staff))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/public/orders/" + guestToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.timeline.length()").value(5))
                .andExpect(jsonPath("$.timeline[4].status").value("COMPLETED"))
                .andExpect(jsonPath("$.estimatedWaitMinutes").value(0));
        assertThat(ownerValue("SELECT points FROM points_ledger WHERE kind = 'EARN' AND order_id = " + orderId))
                .isEqualTo("5");
        owner("UPDATE customers SET company_name = 'B6 Co', tax_code = '1234567890', "
                + "invoice_email = 'b6@example.com', address = 'HCM' WHERE id = " + id);
        mvc.perform(post("/api/pos/orders/" + orderId + "/einvoice").header("Authorization", staff)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.buyerName").value("B6 Co"))
                .andExpect(jsonPath("$.buyerTaxCode").value("1234567890"))
                .andExpect(jsonPath("$.buyerEmail").value("b6@example.com"))
                .andExpect(jsonPath("$.buyerAddress").value("HCM"));
        mvc.perform(post("/api/pos/orders/" + orderId + "/einvoice").header("Authorization", bearer(other)))
                .andExpect(status().isForbidden());
    }

    @Test
    void loyaltyUsesConfiguredTiersAndCheapestActiveReward() throws Exception {
        long id = customer();
        mvc.perform(get("/api/customer/loyalty").header("Authorization", bearer(id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tierQualificationBasis").value("TOTAL_SPENT"))
                .andExpect(jsonPath("$.tierProgressPercent").value(0))
                .andExpect(jsonPath("$.nextTier.code").value("SILVER"))
                .andExpect(jsonPath("$.amountToNextTier").value(500000));
        long rewardId = Long.parseLong(ownerValue("""
                INSERT INTO rewards (name, kind, points_cost, value, valid_days)
                VALUES ('B6 cheapest test', 'VOUCHER', 1, 1000, 1) RETURNING id"""));
        try {
            mvc.perform(get("/api/customer/loyalty").header("Authorization", bearer(id)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cheapestRewardPoints").value(1))
                    .andExpect(jsonPath("$.pointsToCheapestReward").value(1));
        } finally {
            owner("UPDATE rewards SET is_active = false WHERE id = " + rewardId);
        }
        mvc.perform(get("/api/customer/loyalty")).andExpect(status().isUnauthorized());
    }
}

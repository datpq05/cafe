package com.artisan.cafe;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PromotionTests extends IntegrationTestBase {

    @Test
    void uuDaiHangThayTheKhiApMaKhongDungChungVaKhoiPhucKhiGoMa() throws Exception {
        String chu = token("chu");
        String thuNgan = token("quanly");
        long latteM = Long.parseLong(ownerValue(
                "SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'A1' AND pv.name = 'M'"));

        // Tạo khách hàng hạng Vàng (tổng chi tiêu >= 2.500.000đ -> giảm 5%)
        owner("""
                INSERT INTO customers (full_name, phone) VALUES ('Khách Vàng', '0977111222')
                ON CONFLICT (phone) DO NOTHING
                """);
        long goldId = Long.parseLong(ownerValue("SELECT id FROM customers WHERE phone = '0977111222'"));
        // Hoàn tất 1 đơn 3.000.000đ hoặc cập nhật qua câu lệnh test để đạt hạng Vàng? Trigger chặn sửa trực tiếp total_spent,
        // nên tắt tạm trigger hoặc tạo đơn lớn? KHÔNG tắt trigger! Tạo biến thể/nhiều món và trả tiền để đúng thực tế.
        long orderSetupResId = Long.parseLong(ownerValue("""
                INSERT INTO orders (channel, source, customer_id) VALUES ('TAKEAWAY', 'POS', %d) RETURNING id
                """.formatted(goldId)));
        owner("""
                INSERT INTO order_items (order_id, variant_id, quantity) VALUES (%d, %d, 55)
                """.formatted(orderSetupResId, latteM));
        owner("UPDATE orders SET status = 'CONFIRMED' WHERE id = " + orderSetupResId);
        owner("UPDATE orders SET status = 'PREPARING' WHERE id = " + orderSetupResId);
        owner("UPDATE orders SET status = 'READY' WHERE id = " + orderSetupResId);
        owner("""
                INSERT INTO payments (order_id, method, amount, status)
                SELECT id, 'BANK_QR', total, 'PAID' FROM orders WHERE id = %d
                """.formatted(orderSetupResId));
        owner("UPDATE orders SET status = 'COMPLETED' WHERE id = " + orderSetupResId);

        assertThat(Long.parseLong(ownerValue("SELECT total_spent FROM customers WHERE id = " + goldId)))
                .isGreaterThanOrEqualTo(2_500_000L);

        // Tạo mã giảm 10.000đ không dùng chung (stackable = false)
        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "VIP10K",
                                  "name": "Giảm 10k không dùng chung",
                                  "kind": "FIXED",
                                  "value": 10000,
                                  "minOrder": 0,
                                  "forDineIn": true,
                                  "forTakeaway": true,
                                  "stackable": false,
                                  "startsAt": "2025-01-01T00:00:00+07:00",
                                  "endsAt": "2030-01-01T00:00:00+07:00"
                                }
                                """))
                .andExpect(status().isCreated());

        // Tạo đơn mới gồm 2 Latte M (110.000đ) và gắn khách Vàng -> tự giảm 5% = 5.500đ
        String orderBody = mvc.perform(post("/api/pos/orders")
                        .header("Authorization", thuNgan)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "items": [{"variantId": %d, "quantity": 2}]}
                                """.formatted(latteM)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long orderId = json.readTree(orderBody).get("id").asLong();

        mvc.perform(put("/api/pos/orders/" + orderId + "/customer")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\": " + goldId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(5500))
                .andExpect(jsonPath("$.total").value(104500));

        // Áp mã VIP10K (không dùng chung) -> gỡ ưu đãi hạng 5.500đ, giảm 10.000đ
        mvc.perform(post("/api/pos/orders/" + orderId + "/promotion")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"VIP10K\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(10000))
                .andExpect(jsonPath("$.total").value(100000));

        // Gỡ mã VIP10K -> khôi phục ưu đãi hạng 5.500đ
        mvc.perform(delete("/api/pos/orders/" + orderId + "/promotion")
                        .header("Authorization", thuNgan))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(5500));
    }

    @Test
    void chonKhuyenMaiTotNhatBuyXGetYFreeToppingComboVaChanLoi() throws Exception {
        String chu = token("chu");
        String thuNgan = token("quanly");
        long latteM = Long.parseLong(ownerValue(
                "SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'A1' AND pv.name = 'M'"));
        long banhM = Long.parseLong(ownerValue(
                "SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'B1' AND pv.name = 'M'"));

        // Tạo 2 chương trình tự động (code = null): giảm 10% vs giảm 12.000đ
        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Giờ vàng 10%",
                                  "kind": "PERCENT",
                                  "value": 10,
                                  "minOrder": 0,
                                  "forDineIn": true,
                                  "forTakeaway": true,
                                  "stackable": false,
                                  "startsAt": "2025-01-01T00:00:00+07:00",
                                  "endsAt": "2030-01-01T00:00:00+07:00"
                                }
                                """))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Giảm trực tiếp 12k",
                                  "kind": "FIXED",
                                  "value": 12000,
                                  "minOrder": 0,
                                  "forDineIn": true,
                                  "forTakeaway": true,
                                  "stackable": false,
                                  "startsAt": "2025-01-01T00:00:00+07:00",
                                  "endsAt": "2030-01-01T00:00:00+07:00"
                                }
                                """))
                .andExpect(status().isCreated());

        // Mã mua 2 tặng 1, tặng topping, combo 89k, hết hạn, sai kênh, minOrder cao
        mvc.perform(post("/api/admin/promotions").header("Authorization", chu).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "code": "MUA2TANG1",
                          "name": "Mua 2 tặng 1",
                          "kind": "BUY_X_GET_Y",
                          "rule": {"buyQty": 2, "getQty": 1},
                          "minOrder": 0, "forDineIn": true, "forTakeaway": true, "stackable": false,
                          "startsAt": "2025-01-01T00:00:00+07:00", "endsAt": "2030-01-01T00:00:00+07:00"
                        }
                        """)).andExpect(status().isCreated());
        mvc.perform(post("/api/admin/promotions").header("Authorization", chu).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "code": "FREETOP",
                          "name": "Tặng topping",
                          "kind": "FREE_TOPPING",
                          "rule": {"maxQty": 1},
                          "minOrder": 0, "forDineIn": true, "forTakeaway": true, "stackable": false,
                          "startsAt": "2025-01-01T00:00:00+07:00", "endsAt": "2030-01-01T00:00:00+07:00"
                        }
                        """)).andExpect(status().isCreated());
        mvc.perform(post("/api/admin/promotions").header("Authorization", chu).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "code": "COMBO89",
                          "name": "Combo Latte + Bánh 89k",
                          "kind": "COMBO",
                          "rule": {"comboPrice": 89000, "items": [{"variantId": %d, "quantity": 1}, {"variantId": %d, "quantity": 1}]},
                          "minOrder": 0, "forDineIn": true, "forTakeaway": true, "stackable": false,
                          "startsAt": "2025-01-01T00:00:00+07:00", "endsAt": "2030-01-01T00:00:00+07:00"
                        }
                        """.formatted(latteM, banhM))).andExpect(status().isCreated());
        mvc.perform(post("/api/admin/promotions").header("Authorization", chu).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "code": "EXPIRED1",
                          "name": "Hết hạn",
                          "kind": "FIXED", "value": 5000,
                          "minOrder": 0, "forDineIn": true, "forTakeaway": true, "stackable": false,
                          "startsAt": "2020-01-01T00:00:00+07:00", "endsAt": "2021-01-01T00:00:00+07:00"
                        }
                        """)).andExpect(status().isCreated());
        mvc.perform(post("/api/admin/promotions").header("Authorization", chu).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "code": "DINEONLY",
                          "name": "Chỉ tại chỗ",
                          "kind": "FIXED", "value": 5000,
                          "minOrder": 0, "forDineIn": true, "forTakeaway": false, "stackable": false,
                          "startsAt": "2025-01-01T00:00:00+07:00", "endsAt": "2030-01-01T00:00:00+07:00"
                        }
                        """)).andExpect(status().isCreated());

        // Đơn có 2 Latte M (55k x 2) + 1 Bánh M (55k) = 165.000đ
        String orderBody = mvc.perform(post("/api/pos/orders")
                        .header("Authorization", thuNgan)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channel": "TAKEAWAY",
                                  "items": [
                                    {"variantId": %d, "quantity": 2},
                                    {"variantId": %d, "quantity": 1}
                                  ]
                                }
                                """.formatted(latteM, banhM)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long orderId = json.readTree(orderBody).get("id").asLong();

        // Xem danh sách khuyến mãi khả dụng -> sắp xếp theo mức giảm lớn nhất (MUA2TANG1 = 55.000 best, Giờ vàng 10% = 16.500)
        mvc.perform(get("/api/pos/orders/" + orderId + "/promotions/available")
                        .header("Authorization", thuNgan))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("MUA2TANG1"))
                .andExpect(jsonPath("$[0].estimatedDiscount").value(55000))
                .andExpect(jsonPath("$[0].best").value(true))
                .andExpect(jsonPath("$[2].estimatedDiscount").value(16500));

        // Ưu đãi và điểm được ghi trong cùng giao dịch: điểm không hợp lệ phải hoàn tác khuyến mãi.
        mvc.perform(post("/api/pos/orders/" + orderId + "/benefits")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"promotionCode\":\"MUA2TANG1\",\"points\":1}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/pos/orders/" + orderId).header("Authorization", thuNgan))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(0));

        // Áp tự động -> chọn chương trình giảm nhiều nhất (16.500đ)
        mvc.perform(post("/api/pos/orders/" + orderId + "/promotion")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(16500));

        // Gỡ rồi áp FREETOP khi không có topping -> 409 PROMO_NOT_APPLICABLE
        mvc.perform(delete("/api/pos/orders/" + orderId + "/promotion").header("Authorization", thuNgan))
                .andExpect(status().isOk());
        mvc.perform(post("/api/pos/orders/" + orderId + "/promotion")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"FREETOP\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROMO_NOT_APPLICABLE"));

        // Hết hạn & sai kênh bị từ chối đúng mã lỗi
        mvc.perform(post("/api/pos/orders/" + orderId + "/promotion")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"EXPIRED1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROMO_EXPIRED"));
        mvc.perform(post("/api/pos/orders/" + orderId + "/promotion")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"DINEONLY\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROMO_NOT_APPLICABLE"));

        // Áp MUA2TANG1 -> giảm món rẻ nhất 55.000đ
        mvc.perform(post("/api/pos/orders/" + orderId + "/promotion")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"MUA2TANG1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(55000));

        // Gỡ và áp COMBO89 -> (55k + 55k) - 89k = 21.000đ
        mvc.perform(delete("/api/pos/orders/" + orderId + "/promotion").header("Authorization", thuNgan))
                .andExpect(status().isOk());
        mvc.perform(post("/api/pos/orders/" + orderId + "/promotion")
                        .header("Authorization", thuNgan)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"COMBO89\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discountAmount").value(21000));
    }

    @Test
    void haiNguoiApMaConMotLuotCungLucChiMotNguoiDuoc() throws Exception {
        String chu = token("chu");
        String thuNgan = token("quanly");
        long latteM = Long.parseLong(ownerValue(
                "SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id WHERE p.sku = 'A1' AND pv.name = 'M'"));

        mvc.perform(post("/api/admin/promotions")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "LAST1",
                                  "name": "Còn đúng 1 lượt",
                                  "kind": "FIXED",
                                  "value": 5000,
                                  "minOrder": 0,
                                  "usageLimit": 1,
                                  "forDineIn": true,
                                  "forTakeaway": true,
                                  "stackable": false,
                                  "startsAt": "2025-01-01T00:00:00+07:00",
                                  "endsAt": "2030-01-01T00:00:00+07:00"
                                }
                                """))
                .andExpect(status().isCreated());

        String o1Res = mvc.perform(post("/api/pos/orders").header("Authorization", thuNgan)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(latteM)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String o2Res = mvc.perform(post("/api/pos/orders").header("Authorization", thuNgan)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channel": "TAKEAWAY", "items": [{"variantId": %d, "quantity": 1}]}
                                """.formatted(latteM)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long o1 = json.readTree(o1Res).get("id").asLong();
        long o2 = json.readTree(o2Res).get("id").asLong();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                go.await();
                return mvc.perform(post("/api/pos/orders/" + o1 + "/promotion")
                                .header("Authorization", thuNgan)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"code\": \"LAST1\"}"))
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                go.await();
                return mvc.perform(post("/api/pos/orders/" + o2 + "/promotion")
                                .header("Authorization", thuNgan)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"code\": \"LAST1\"}"))
                        .andReturn().getResponse().getStatus();
            });
            ready.await();
            go.countDown();
            int s1 = f1.get();
            int s2 = f2.get();
            assertThat(new int[]{s1, s2}).containsExactlyInAnyOrder(200, 409);
        }
    }
}

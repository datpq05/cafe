package com.artisan.cafe;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.test.web.servlet.ResultActions;
import com.artisan.cafe.service.impl.ExpireOrdersJob;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PublicOrderTests extends OrderTestBase {

    private static final AtomicInteger IPS = new AtomicInteger();

    @Autowired
    ExpireOrdersJob job;
    @Autowired
    @Qualifier("brokerChannel")
    ExecutorSubscribableChannel broker;

    private final List<JsonNode> published = new CopyOnWriteArrayList<>();
    private ChannelInterceptor spy;

    @BeforeEach
    void listen() {
        spy = new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                if (ORDERS_TOPIC.equals(SimpMessageHeaderAccessor.getDestination(message.getHeaders()))
                        && message.getPayload() instanceof byte[] bytes) {
                    published.add(json.readTree(bytes));
                }
                return message;
            }
        };
        broker.addInterceptor(spy);
    }

    @AfterEach
    void stopListening() {
        broker.removeInterceptor(spy);
    }

    /** Mỗi kiểm thử dùng IP riêng để không chạm giới hạn của nhau. */
    static String newIp() {
        return "10.20." + (IPS.incrementAndGet() / 250) + "." + (IPS.get() % 250 + 1);
    }

    ResultActions publicPost(String ip, Object body, UUID key) throws Exception {
        var request = post("/api/public/orders").contentType(MediaType.APPLICATION_JSON)
                .with(r -> {
                    r.setRemoteAddr(ip);
                    return r;
                });
        if (key != null) {
            request = request.header("Idempotency-Key", key.toString());
        }
        return mvc.perform(request.content(json.writeValueAsString(body)));
    }

    ResultActions order(Map<String, Object> body) throws Exception {
        return publicPost(newIp(), body, UUID.randomUUID());
    }

    static Map<String, Object> web(String channel, UUID qr, Map<String, Object>... lines) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("channel", channel);
        if (qr != null) {
            body.put("qrToken", qr.toString());
        }
        body.put("items", List.of(lines));
        return body;
    }

    UUID qrOf(long tableId) {
        return owner.sql("SELECT qr_token FROM cafe_tables WHERE id = ?").param(tableId).query(UUID.class).single();
    }

    @Test
    void qrOrderIsBoundToTheTableAndReturnsTrackingToken() throws Exception {
        long table = newTable();
        UUID qr = qrOf(table);
        mvc.perform(get("/api/public/tables/" + qr)).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").exists()).andExpect(jsonPath("$.area").exists());

        JsonNode created = tree(order(web("DINE_IN", qr, line(latteM, 2, pearl))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("QR")).andExpect(jsonPath("$.channel").value("DINE_IN"))
                .andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.total").value(124_000))
                .andExpect(jsonPath("$.guestToken").exists()).andExpect(jsonPath("$.id").doesNotExist()));
        String token = created.get("guestToken").asString();
        long id = owner.sql("SELECT id FROM orders WHERE guest_token = ?::uuid").param(token).query(Long.class).single();
        assertThat(orderValue(id, "table_id")).isEqualTo(String.valueOf(table));
        assertThat(orderValue(id, "source")).isEqualTo("QR");
        assertThat(orderValue(id, "created_by")).isNull();

        mvc.perform(get("/api/public/orders/" + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(created.get("code").asString()))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.guestPhone").doesNotExist());
        await().untilAsserted(() -> assertThat(published).anyMatch(m -> m.get("id").asLong() == id));
    }

    @Test
    void takeawayWebOrderAndTrackingTokenMustBeCorrect() throws Exception {
        Map<String, Object> body = web("TAKEAWAY", null, line(latteS, 1));
        body.put("guestName", "Lan");
        body.put("pickupAt", OffsetDateTime.now().plusHours(1).toString());
        JsonNode created = tree(order(body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("WEB")).andExpect(jsonPath("$.queueNumber").isNumber()));
        mvc.perform(get("/api/public/orders/" + created.get("guestToken").asString())).andExpect(status().isOk());
        mvc.perform(get("/api/public/orders/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/orders/khong-phai-uuid")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/public/tables/" + UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void channelAndQrMustMatch() throws Exception {
        order(web("DINE_IN", null, line(latteS, 1))).andExpect(status().isBadRequest());
        order(web("TAKEAWAY", qrOf(newTable()), line(latteS, 1))).andExpect(status().isBadRequest());
        order(web("DINE_IN", UUID.randomUUID(), line(latteS, 1))).andExpect(status().isNotFound());
        long table = newTable();
        owner.sql("UPDATE cafe_tables SET is_active = false WHERE id = ?").param(table).update();
        order(web("DINE_IN", qrOf(table), line(latteS, 1))).andExpect(status().isNotFound());
    }

    @Test
    void ingredientShortageRejectsWebOrderButSoldOutAlsoRejected() throws Exception {
        long before = count("SELECT count(*) FROM orders");
        order(web("TAKEAWAY", null, line(latteS, 1), line(lowStockVariant, 1)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCT_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString(lowStockName)));
        order(web("TAKEAWAY", null, line(softOutVariant, 1)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCT_UNAVAILABLE"));
        assertThat(count("SELECT count(*) FROM orders")).isEqualTo(before);
    }

    @Test
    void changedPriceReturns409AndSavesNothing() throws Exception {
        long before = count("SELECT count(*) FROM orders");
        Map<String, Object> body = web("TAKEAWAY", null, line(latteS, 1));
        body.put("expectedTotal", 1);
        order(body).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRICE_CHANGED"));
        assertThat(count("SELECT count(*) FROM orders")).isEqualTo(before);
        body.put("expectedTotal", 49_000);
        order(body).andExpect(status().isCreated());
    }

    @Test
    void closedChannelIsRejected() throws Exception {
        owner.sql("UPDATE settings SET value = 'false' WHERE key = 'order.allow_takeaway'").update();
        try {
            order(web("TAKEAWAY", null, line(latteS, 1))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CHANNEL_CLOSED"));
        } finally {
            owner.sql("UPDATE settings SET value = 'true' WHERE key = 'order.allow_takeaway'").update();
        }
    }

    @Test
    void limitsLinesUnitsAndRequiresIdempotencyKey() throws Exception {
        order(web("TAKEAWAY", null, line(latteS, 21))).andExpect(status().isBadRequest());
        @SuppressWarnings("unchecked")
        Map<String, Object>[] many = new Map[21];
        java.util.Arrays.fill(many, line(latteS, 1));
        order(web("TAKEAWAY", null, many)).andExpect(status().isBadRequest());
        publicPost(newIp(), web("TAKEAWAY", null, line(latteS, 1)), null).andExpect(status().isBadRequest());
    }

    @Test
    void sameKeyFromSameIpCreatesOneOrderAndMustNotShareAcrossIps() throws Exception {
        long before = count("SELECT count(*) FROM orders");
        String ip = newIp();
        UUID key = UUID.randomUUID();
        Map<String, Object> body = web("TAKEAWAY", null, line(latteS, 1));
        JsonNode first = tree(publicPost(ip, body, key).andExpect(status().isCreated()));
        JsonNode again = tree(publicPost(ip, body, key).andExpect(status().isCreated()));
        assertThat(again.get("guestToken").asString()).isEqualTo(first.get("guestToken").asString());
        assertThat(count("SELECT count(*) FROM orders")).isEqualTo(before + 1);
        JsonNode other = tree(publicPost(newIp(), body, key).andExpect(status().isCreated()));
        assertThat(other.get("guestToken").asString()).isNotEqualTo(first.get("guestToken").asString());
    }

    @Test
    void elevenOrdersFromOneIpInTheWindowGetTooManyRequests() throws Exception {
        String ip = newIp();
        for (int i = 0; i < 10; i++) {
            publicPost(ip, web("TAKEAWAY", null, line(latteS, 1)), UUID.randomUUID()).andExpect(status().isCreated());
        }
        publicPost(ip, web("TAKEAWAY", null, line(latteS, 1)), UUID.randomUUID())
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
        publicPost(newIp(), web("TAKEAWAY", null, line(latteS, 1)), UUID.randomUUID()).andExpect(status().isCreated());
    }

    @Test
    void expiredUnpaidWebOrdersAreCancelledWithReasonAndBroadcast() throws Exception {
        String token = tree(order(web("TAKEAWAY", null, line(latteS, 1))).andExpect(status().isCreated()))
                .get("guestToken").asString();
        long id = owner.sql("SELECT id FROM orders WHERE guest_token = ?::uuid").param(token).query(Long.class).single();
        long paid = createdId(takeaway(line(latteS, 1)));
        long qrOrder = owner.sql("SELECT id FROM orders WHERE guest_token = ?::uuid")
                .param(tree(order(web("DINE_IN", qrOf(newTable()), line(latteS, 1)))).get("guestToken").asString())
                .query(Long.class).single();

        assertThat(job.expireOlderThan(OffsetDateTime.now().minusMinutes(30), 30)).isZero();
        assertThat(orderValue(id, "status")).isEqualTo("PENDING");
        published.clear();

        job.expireOlderThan(OffsetDateTime.now().plusMinutes(1), 30);
        assertThat(orderValue(id, "status")).isEqualTo("CANCELLED");
        assertThat(orderValue(id, "cancel_reason")).contains("30 phút");
        assertThat(orderValue(qrOrder, "status")).isEqualTo("PENDING"); // đơn QR trả sau
        assertThat(orderValue(paid, "source")).isEqualTo("POS");
        assertThat(orderValue(paid, "status")).isEqualTo("PENDING");
        await().untilAsserted(() -> assertThat(published)
                .anyMatch(m -> m.get("id").asLong() == id && "CANCELLED".equals(m.get("status").asString())));
        mvc.perform(get("/api/public/orders/" + token)).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void paidOrConfirmedWebOrdersAreNotExpired() throws Exception {
        long paid = idOf(order(web("TAKEAWAY", null, line(latteS, 1))));
        pay(paid);
        long confirmed = idOf(order(web("TAKEAWAY", null, line(latteS, 1))));
        owner.sql("UPDATE orders SET status = 'CONFIRMED' WHERE id = ?").param(confirmed).update();
        job.expireOlderThan(OffsetDateTime.now().plusMinutes(1), 30);
        assertThat(orderValue(paid, "status")).isNotEqualTo("CANCELLED");
        assertThat(orderValue(confirmed, "status")).isEqualTo("CONFIRMED");
    }

    @Test
    void concurrentJobsCancelEachOrderOnlyOnce() throws Exception {
        long id = idOf(order(web("TAKEAWAY", null, line(latteS, 1))));
        var pool = Executors.newFixedThreadPool(4);
        var start = new CountDownLatch(1);
        List<Future<Integer>> runs = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            runs.add(pool.submit(() -> {
                start.await();
                return job.expireOlderThan(OffsetDateTime.now().plusMinutes(1), 30);
            }));
        }
        start.countDown();
        int total = 0;
        for (Future<Integer> run : runs) {
            total += run.get();
        }
        pool.shutdown();
        assertThat(count("SELECT count(*) FROM order_status_history WHERE order_id = ? AND new_status = 'CANCELLED'", id))
                .isEqualTo(1);
        assertThat(orderValue(id, "status")).isEqualTo("CANCELLED");
        assertThat(total).isGreaterThanOrEqualTo(1);
    }

    private long idOf(ResultActions created) throws Exception {
        String token = tree(created.andExpect(status().isCreated())).get("guestToken").asString();
        return owner.sql("SELECT id FROM orders WHERE guest_token = ?::uuid").param(token).query(Long.class).single();
    }
}

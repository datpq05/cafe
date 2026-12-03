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
    private final List<JsonNode> queueSignals = new CopyOnWriteArrayList<>();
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
                if ("/topic/public/queue".equals(SimpMessageHeaderAccessor.getDestination(message.getHeaders()))
                        && message.getPayload() instanceof byte[] bytes) {
                    queueSignals.add(json.readTree(bytes));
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
        body.put("guestPhone", "0900000001");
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
    void guestOrderRequiresPhoneWhenNotLoggedIn() throws Exception {
        Map<String, Object> body = web("TAKEAWAY", null, line(latteS, 1));
        body.remove("guestPhone");
        order(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void channelAndQrMustMatch() throws Exception {
        order(web("DINE_IN", null, line(latteS, 1))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.queueNumber").isNumber());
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
        assertThat(orderValue(qrOrder, "status")).isEqualTo("CANCELLED"); // QR chưa ai xác nhận
        assertThat(orderValue(qrOrder, "cancel_reason")).contains("QR");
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

    // ---- gọi thêm món qua QR (D03) ----

    ResultActions addItems(String token, Object body, UUID key) throws Exception {
        return publicAdd(newIp(), token, body, key);
    }

    ResultActions publicAdd(String ip, String token, Object body, UUID key) throws Exception {
        var request = post("/api/public/orders/" + token + "/items").contentType(MediaType.APPLICATION_JSON)
                .with(r -> {
                    r.setRemoteAddr(ip);
                    return r;
                });
        if (key != null) {
            request = request.header("Idempotency-Key", key.toString());
        }
        return mvc.perform(request.content(json.writeValueAsString(body)));
    }

    @SafeVarargs
    static Map<String, Object> more(Map<String, Object>... lines) {
        return Map.of("items", List.of(lines));
    }

    String qrOrder(long table) throws Exception {
        return tree(order(web("DINE_IN", qrOf(table), line(latteS, 1))).andExpect(status().isCreated()))
                .get("guestToken").asString();
    }

    @Test
    void tokenCuKhongDuocPhatLaiSauKhiGanKhach() throws Exception {
        String token = qrOrder(newTable());
        long id = idByToken(token);
        UUID key = UUID.randomUUID();
        var body = more(line(latteM, 1));
        addItems(token, body, key).andExpect(status().isCreated());
        long customer = owner.sql("INSERT INTO customers(full_name,phone) VALUES (?,?) RETURNING id")
                .params("Khách QR", "09" + String.format("%08d",
                        java.util.concurrent.ThreadLocalRandom.current().nextInt(100_000_000)))
                .query(Long.class).single();
        owner.sql("UPDATE orders SET customer_id = ? WHERE id = ?").params(customer, id).update();
        addItems(token, body, key).andExpect(status().isNotFound());
        assertThat(count("SELECT count(*) FROM order_items WHERE order_id = ?", id)).isEqualTo(2);
    }

    long idByToken(String token) {
        return owner.sql("SELECT id FROM orders WHERE guest_token = ?::uuid").param(token).query(Long.class).single();
    }

    @Test
    void extraItemsJoinOpenQrOrderInPendingConfirmedAndPreparing() throws Exception {
        for (String state : new String[] {"PENDING", "CONFIRMED", "PREPARING"}) {
            String token = qrOrder(newTable());
            long id = idByToken(token);
            if (!state.equals("PENDING")) {
                advance(id, state.equals("CONFIRMED") ? new String[] {"CONFIRMED"} : new String[] {"CONFIRMED", "PREPARING"});
            }
            published.clear();
            JsonNode after = tree(addItems(token, more(line(latteM, 1)), UUID.randomUUID())
                    .andExpect(status().isCreated()));
            assertThat(after.get("guestToken").asString()).isEqualTo(token);
            assertThat(after.get("items").size()).isEqualTo(2);
            assertThat(after.get("total").asLong()).isEqualTo(104_000);
            assertThat(count("SELECT count(*) FROM orders WHERE parent_order_id = ?", id)).isZero();
            await().untilAsserted(() -> assertThat(published).anyMatch(m -> m.get("id").asLong() == id));
        }
    }

    @Test
    void itemAddedWhilePreparingStaysQueuedAndKitchenStartsItAlone() throws Exception {
        String token = qrOrder(newTable());
        long id = idByToken(token);
        advance(id, "CONFIRMED", "PREPARING");
        addItems(token, more(line(latteM, 1)), UUID.randomUUID()).andExpect(status().isCreated());
        long lateItem = owner.sql("SELECT max(id) FROM order_items WHERE order_id = ?").param(id).query(Long.class).single();
        assertThat(owner.sql("SELECT kitchen_status FROM order_items WHERE id = ?").param(lateItem)
                .query(String.class).single()).isEqualTo("QUEUED");
        send("/api/pos/orders/" + id + "/items/" + lateItem + "/start", barista, null, null).andExpect(status().isOk());
        assertThat(owner.sql("SELECT kitchen_status FROM order_items WHERE id = ?").param(lateItem)
                .query(String.class).single()).isEqualTo("PREPARING");
    }

    @Test
    void readyOrPaidQrOrderOpensANewQrOrderAtTheSameTable() throws Exception {
        long table = newTable();
        String ready = qrOrder(table);
        long readyId = idByToken(ready);
        advance(readyId, "CONFIRMED", "PREPARING", "READY");
        JsonNode next = tree(addItems(ready, more(line(latteM, 1)), UUID.randomUUID()).andExpect(status().isCreated()));
        assertThat(next.get("guestToken").asString()).isNotEqualTo(ready);
        long nextId = idByToken(next.get("guestToken").asString());
        assertThat(orderValue(nextId, "parent_order_id")).isEqualTo(String.valueOf(readyId));
        assertThat(orderValue(nextId, "table_id")).isEqualTo(String.valueOf(table));
        assertThat(orderValue(nextId, "source")).isEqualTo("QR");
        assertThat(next.get("items").size()).isEqualTo(1);

        long paidTable = newTable();
        String paid = qrOrder(paidTable);
        long paidId = idByToken(paid);
        pay(paidId);
        JsonNode again = tree(addItems(paid, more(line(latteM, 1)), UUID.randomUUID()).andExpect(status().isCreated()));
        assertThat(again.get("guestToken").asString()).isNotEqualTo(paid);
        assertThat(orderValue(idByToken(again.get("guestToken").asString()), "parent_order_id"))
                .isEqualTo(String.valueOf(paidId));
        await().untilAsserted(() -> assertThat(published).anyMatch(m -> m.get("id").asLong() == nextId));
    }

    @Test
    void finishedQrOrderRejectsExtraItems() throws Exception {
        String cancelled = qrOrder(newTable());
        owner.sql("UPDATE orders SET status = 'CANCELLED', cancel_reason = 'thử' WHERE guest_token = ?::uuid")
                .param(cancelled).update();
        addItems(cancelled, more(line(latteM, 1)), UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_LOCKED"));
        String done = qrOrder(newTable());
        long doneId = idByToken(done);
        pay(doneId);
        advance(doneId, "CONFIRMED", "PREPARING", "READY", "COMPLETED");
        addItems(done, more(line(latteM, 1)), UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_LOCKED"));
    }

    @Test
    void wrongOrNonQrTokenLooksTheSame() throws Exception {
        String web = tree(order(web("TAKEAWAY", null, line(latteS, 1))).andExpect(status().isCreated()))
                .get("guestToken").asString();
        String pos = owner.sql("SELECT guest_token::text FROM orders WHERE id = ?").param(createdId(takeaway(line(latteS, 1))))
                .query(String.class).single();
        String message = null;
        for (String token : new String[] {UUID.randomUUID().toString(), web, pos}) {
            JsonNode error = tree(addItems(token, more(line(latteS, 1)), UUID.randomUUID()).andExpect(status().isNotFound()));
            message = message == null ? error.get("message").asString() : message;
            assertThat(error.get("message").asString()).isEqualTo(message);
        }
        addItems("khong-phai-uuid", more(line(latteS, 1)), UUID.randomUUID()).andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM order_items WHERE order_id = (SELECT id FROM orders WHERE guest_token = ?::uuid)", web))
                .isEqualTo(1);
    }

    @Test
    void extraItemsCheckStockKeyRateLimitAndLineLimits() throws Exception {
        String token = qrOrder(newTable());
        addItems(token, more(line(lowStockVariant, 1)), UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_UNAVAILABLE"));
        addItems(token, more(line(latteS, 1)), null).andExpect(status().isBadRequest());
        addItems(token, more(line(latteS, 21)), UUID.randomUUID()).andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM order_items WHERE order_id = ?", idByToken(token))).isEqualTo(1);

        UUID key = UUID.randomUUID();
        String ip = newIp();
        publicAdd(ip, token, more(line(latteS, 1)), key).andExpect(status().isCreated());
        publicAdd(ip, token, more(line(latteS, 1)), key).andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM order_items WHERE order_id = ?", idByToken(token))).isEqualTo(2);

        String limited = newIp();
        for (int i = 0; i < 10; i++) {
            publicAdd(limited, token, more(line(latteS, 1)), UUID.randomUUID()).andExpect(status().isCreated());
        }
        publicAdd(limited, token, more(line(latteS, 1)), UUID.randomUUID()).andExpect(status().isTooManyRequests());
    }

    @Test
    void publicItemsDoNotExposeInternalIds() throws Exception {
        String token = tree(order(web("DINE_IN", qrOf(newTable()), line(latteM, 1, pearl)))).get("guestToken").asString();
        JsonNode item = tree(mvc.perform(get("/api/public/orders/" + token)).andExpect(status().isOk())).get("items").get(0);
        assertThat(item.has("id")).isFalse();
        assertThat(item.has("variantId")).isFalse();
        assertThat(item.has("station")).isFalse();
        assertThat(item.get("productName").asString()).isNotBlank();
        assertThat(item.get("lineTotal").asLong()).isEqualTo(62_000);
        assertThat(item.get("options").get(0).has("optionValueId")).isFalse();
        assertThat(item.get("options").get(0).get("name").asString()).isEqualTo("Trân châu");
    }

    // ---- hàng đợi số gọi ----

    @Test
    void queueShowsOnlyNumbersAndSignalsAfterCommit() throws Exception {
        long preparing = createdId(takeaway(line(latteS, 1)));
        long ready = createdId(takeaway(line(latteS, 1)));
        long pending = createdId(takeaway(line(latteS, 1)));
        advance(preparing, "CONFIRMED", "PREPARING");
        advance(ready, "CONFIRMED", "PREPARING", "READY");
        int pn = Integer.parseInt(orderValue(preparing, "queue_number"));
        int rn = Integer.parseInt(orderValue(ready, "queue_number"));
        int qn = Integer.parseInt(orderValue(pending, "queue_number"));
        JsonNode queue = tree(mvc.perform(get("/api/public/queue")).andExpect(status().isOk()));
        assertThat(queue.get("serving").toString()).contains(String.valueOf(rn));
        assertThat(queue.get("preparing").toString()).contains(String.valueOf(pn));
        assertThat(queue.get("preparing").toString() + queue.get("serving")).doesNotContain("\"name\"");
        assertThat(queue.get("preparing").valueStream().map(JsonNode::asInt)).doesNotContain(qn);
        assertThat(queue.get("serving").valueStream().map(JsonNode::asInt)).doesNotContain(pn);

        queueSignals.clear();
        send("/api/pos/orders/" + preparing + "/ready", barista, null, null).andExpect(status().isOk());
        await().untilAsserted(() -> assertThat(queueSignals).isNotEmpty());
        assertThat(queueSignals.get(0).has("name")).isFalse();
    }

    @Test
    void expiringQrOrderSignalsQueueOnlyForTakeaway() throws Exception {
        long id = idByToken(tree(order(web("TAKEAWAY", null, line(latteS, 1)))).get("guestToken").asString());
        queueSignals.clear();
        job.expireOlderThan(OffsetDateTime.now().plusMinutes(1), 30);
        assertThat(orderValue(id, "status")).isEqualTo("CANCELLED");
        await().untilAsserted(() -> assertThat(queueSignals).isNotEmpty());
    }

    @Test
    void confirmedQrOrderIsNotExpiredAndPendingQrOrderFreesTheTable() throws Exception {
        long table = newTable();
        long pendingId = idByToken(qrOrder(table));
        assertThat(count("SELECT order_count FROM v_table_status WHERE id = ?", table)).isEqualTo(1);
        long confirmed = idByToken(qrOrder(newTable()));
        advance(confirmed, "CONFIRMED");
        job.expireOlderThan(OffsetDateTime.now().plusMinutes(1), 30);
        assertThat(orderValue(pendingId, "status")).isEqualTo("CANCELLED");
        assertThat(count("SELECT coalesce(order_count, 0) FROM v_table_status WHERE id = ?", table)).isZero();
        assertThat(orderValue(confirmed, "status")).isEqualTo("CONFIRMED");
    }

    @Test
    void posFollowUpOnPaidQrOrderIsPosAndNotExpired() throws Exception {
        String token = qrOrder(newTable());
        long parent = idByToken(token);
        pay(parent);
        JsonNode child = tree(send("/api/pos/orders/" + parent + "/items", cashier, more(line(latteM, 1)), UUID.randomUUID())
                .andExpect(status().isCreated()));
        long childId = child.get("id").asLong();
        assertThat(orderValue(childId, "source")).isEqualTo("POS");
        assertThat(orderValue(childId, "parent_order_id")).isEqualTo(String.valueOf(parent));
        job.expireOlderThan(OffsetDateTime.now().plusMinutes(1), 30);
        assertThat(orderValue(childId, "status")).isEqualTo("PENDING");
    }
}

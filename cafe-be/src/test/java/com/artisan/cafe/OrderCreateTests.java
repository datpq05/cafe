package com.artisan.cafe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderCreateTests extends OrderTestBase {

    @Test
    void locDonTheoKhoangNgayKinhDoanh() throws Exception {
        JsonNode order = created(takeaway(line(latteS, 1)));
        java.time.LocalDate date = java.time.LocalDate.parse(order.get("businessDate").asString());
        mvc.perform(get("/api/pos/orders").header("Authorization", cashier)
                        .param("from", date.toString()).param("to", date.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + order.get("id").asLong() + ")]").exists());
        mvc.perform(get("/api/pos/orders").header("Authorization", cashier)
                        .param("from", date.plusDays(1).toString()).param("to", date.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void themMonIdempotentVaQuyenDocPos() throws Exception {
        long id = createdId(takeaway(line(latteM, 1)));
        String path = "/api/pos/orders/" + id + "/items";
        var body = Map.of("items", List.of(line(latteM, 1)));
        send(path, cashier, body, null).andExpect(status().isBadRequest());
        UUID key = UUID.randomUUID();
        JsonNode first = tree(send(path, cashier, body, key).andExpect(status().isCreated()));
        assertThat(tree(send(path, cashier, body, key).andExpect(status().isCreated()))).isEqualTo(first);
        send(path, cashier, Map.of("items", List.of(line(latteM, 2))), key)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_MISMATCH"));
        assertThat(count("SELECT count(*) FROM order_items WHERE order_id = ?", id)).isEqualTo(2);
        mvc.perform(get("/api/pos/orders").header("Authorization", barista)).andExpect(status().isForbidden());
        mvc.perform(get("/api/pos/orders/" + id).header("Authorization", barista)).andExpect(status().isForbidden());
        mvc.perform(get("/api/pos/kitchen").header("Authorization", barista)).andExpect(status().isOk());
    }

    @Test
    void phatLaiGoiThemDonReadyKhongTaoHaiDonCon() throws Exception {
        long parent = createdId(dineIn(newTable(), line(latteM, 1)));
        advance(parent, "CONFIRMED", "PREPARING", "READY");
        String path = "/api/pos/orders/" + parent + "/items";
        var body = Map.of("items", List.of(line(latteS, 1)));
        UUID key = UUID.randomUUID();
        JsonNode first = tree(send(path, cashier, body, key).andExpect(status().isCreated()));
        assertThat(tree(send(path, cashier, body, key).andExpect(status().isCreated()))).isEqualTo(first);
        assertThat(count("SELECT count(*) FROM orders WHERE parent_order_id = ?", parent)).isEqualTo(1);
    }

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

    @Test
    void dineInOrderTakesPricesFromDatabaseAndIgnoresClientPrices() throws Exception {
        long table = newTable();
        Map<String, Object> item = line(latteM, 2, pearl);
        item.put("basePrice", 1);
        item.put("lineTotal", 1);
        Map<String, Object> body = dineIn(table, item);
        body.put("total", 1);

        create(cashier, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.startsWith("A")))
                .andExpect(jsonPath("$.channel").value("DINE_IN"))
                .andExpect(jsonPath("$.source").value("POS"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.tableId").value(table))
                .andExpect(jsonPath("$.queueNumber").isNumber())
                .andExpect(jsonPath("$.subtotal").value(124_000))
                .andExpect(jsonPath("$.total").value(124_000))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].productName").value("Artisan Latte"))
                .andExpect(jsonPath("$.items[0].variantName").value("M"))
                .andExpect(jsonPath("$.items[0].basePrice").value(55_000))
                .andExpect(jsonPath("$.items[0].optionsPrice").value(7_000))
                .andExpect(jsonPath("$.items[0].lineTotal").value(124_000))
                .andExpect(jsonPath("$.items[0].kitchenStatus").value("QUEUED"))
                .andExpect(jsonPath("$.items[0].options[0].name").value("Trân châu"))
                .andExpect(jsonPath("$.items[0].options[0].price").value(7_000))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].newStatus").value("PENDING"))
                .andExpect(jsonPath("$.history[0].changedById").value(cashierId))
                .andExpect(jsonPath("$.warnings.length()").value(0));
    }

    @Test
    void takeawayOrderGetsDailyQueueNumberAndNoTable() throws Exception {
        JsonNode first = created(takeaway(line(latteS, 1)));
        JsonNode second = created(takeaway(line(latteS, 1)));
        assertThat(first.get("channel").asString()).isEqualTo("TAKEAWAY");
        assertThat(first.get("tableId").isNull()).isTrue();
        assertThat(first.get("queueNumber").asInt()).isPositive();
        assertThat(second.get("queueNumber").asInt()).isEqualTo(first.get("queueNumber").asInt() + 1);
        assertThat(orderValue(first.get("id").asLong(), "business_date")).isEqualTo(first.get("businessDate").asString());
    }

    @Test
    void channelAndTableMustMatch() throws Exception {
        Map<String, Object> noTable = dineIn(0, line(latteM, 1));
        noTable.remove("tableId");
        create(cashier, noTable).andExpect(status().isCreated())
                .andExpect(jsonPath("$.queueNumber").isNumber())
                .andExpect(jsonPath("$.tableId").doesNotExist());

        Map<String, Object> takeawayWithTable = takeaway(line(latteM, 1));
        takeawayWithTable.put("tableId", newTable());
        create(cashier, takeawayWithTable).andExpect(status().isBadRequest());

        create(cashier, dineIn(999_999, line(latteM, 1))).andExpect(status().isNotFound());

        long closed = newTable();
        owner.sql("UPDATE cafe_tables SET is_active = false WHERE id = ?").param(closed).update();
        create(cashier, dineIn(closed, line(latteM, 1))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TABLE_UNAVAILABLE"));

        Map<String, Object> empty = dineIn(newTable());
        create(cashier, empty).andExpect(status().isBadRequest());
        Map<String, Object> zero = dineIn(newTable(), line(latteM, 0));
        create(cashier, zero).andExpect(status().isBadRequest());
        create(cashier, dineIn(newTable(), line(123_456_789, 1))).andExpect(status().isBadRequest());
    }

    @Test
    void soldOutItemRejectsTheWholeRequestAndSavesNothing() throws Exception {
        long table = newTable();
        long before = count("SELECT count(*) FROM orders");
        long items = count("SELECT count(*) FROM order_items");
        int published = this.published.size();

        create(cashier, dineIn(table, line(latteM, 1), line(softOutVariant, 1)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PRODUCT_UNAVAILABLE"));

        assertThat(count("SELECT count(*) FROM orders")).isEqualTo(before);
        assertThat(count("SELECT count(*) FROM order_items")).isEqualTo(items);
        assertThat(count("SELECT count(*) FROM orders WHERE table_id = ?", table)).isZero();
        assertThat(this.published).hasSize(published);
    }

    @Test
    void sameIdempotencyKeyCreatesOneOrder() throws Exception {
        long table = newTable();
        UUID key = UUID.randomUUID();
        Map<String, Object> body = dineIn(table, line(latteM, 1));

        JsonNode first = tree(send("/api/pos/orders", cashier, body, key).andExpect(status().isCreated()));
        JsonNode again = tree(send("/api/pos/orders", cashier, body, key).andExpect(status().isCreated()));

        assertThat(again).isEqualTo(first);
        assertThat(count("SELECT count(*) FROM orders WHERE table_id = ?", table)).isEqualTo(1);

        send("/api/pos/orders", cashier, dineIn(table, line(latteM, 2)), key)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_MISMATCH"));
        assertThat(count("SELECT count(*) FROM orders WHERE table_id = ?", table)).isEqualTo(1);
    }

    @Test
    void creatingAnOrderRequiresIdempotencyKey() throws Exception {
        long table = newTable();
        send("/api/pos/orders", cashier, dineIn(table, line(latteM, 1)), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        send("/api/pos/orders", cashier, dineIn(table, line(latteM, 1)), null);
        assertThat(count("SELECT count(*) FROM orders WHERE table_id = ?", table)).isZero();
    }

    @Test
    void optionGroupRulesAreEnforced() throws Exception {
        long table = newTable();
        create(cashier, dineIn(table, line(teaVariant, 1))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        create(cashier, dineIn(table, line(teaVariant, 1, sugar70, sugar100))).andExpect(status().isBadRequest());
        create(cashier, dineIn(table, line(latteM, 1, pearl, cheese, foreignOption))).andExpect(status().isBadRequest());
        create(cashier, dineIn(table, line(latteM, 1, foreignOption))).andExpect(status().isBadRequest());
        create(cashier, dineIn(table, line(latteM, 1, pearl, pearl))).andExpect(status().isBadRequest());
        create(cashier, dineIn(table, line(latteM, 1, 999_999))).andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM orders WHERE table_id = ?", table)).isZero();

        create(cashier, dineIn(table, line(teaVariant, 1, sugar70), line(latteM, 1, pearl, cheese)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.total").value(45_000 + 55_000 + 17_000));
    }

    @Test
    void posOnlyWarnsAboutMissingIngredients() throws Exception {
        create(cashier, takeaway(line(lowStockVariant, 1))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(60_000))
                .andExpect(jsonPath("$.warnings[0]").value(lowStockName));
    }

    @Test
    void dineInOrderCanBeConfirmedBeforePayment() throws Exception {
        long id = createdId(dineIn(newTable(), line(latteM, 1)));

        action(id, "confirm", cashier).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[1].oldStatus").value("PENDING"))
                .andExpect(jsonPath("$.history[1].newStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.history[1].changedByName").exists());
        action(id, "confirm", cashier).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_INVALID_TRANSITION"));
    }

    @Test
    void unpaidTakeawayCannotBeConfirmedWhenPrepaymentRequired() throws Exception {
        long id = createdId(takeaway(line(latteM, 1)));

        action(id, "confirm", cashier).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_REQUIRED"));
        assertThat(orderValue(id, "status")).isEqualTo("PENDING");

        pay(id);
        action(id, "confirm", cashier).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.payments[0].method").value("CASH"))
                .andExpect(jsonPath("$.payments[0].amount").value(55_000));
    }

    @Test
    void takeawayPrepaymentCanBeSwitchedOff() throws Exception {
        long id = createdId(takeaway(line(latteM, 1)));
        owner.sql("UPDATE settings SET value = 'false' WHERE key = 'order.takeaway_prepaid'").update();
        try {
            action(id, "confirm", cashier).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        } finally {
            owner.sql("UPDATE settings SET value = 'true' WHERE key = 'order.takeaway_prepaid'").update();
        }
    }

    @Test
    void orderCompletesOnlyWhenPaidForBothChannels() throws Exception {
        long table = newTable();
        long dineIn = createdId(dineIn(table, line(latteM, 1)));
        action(dineIn, "complete", cashier).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_INVALID_TRANSITION"));

        action(dineIn, "confirm", cashier).andExpect(status().isOk());
        advance(dineIn, "PREPARING", "READY");
        action(dineIn, "complete", cashier).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_REQUIRED"));
        assertThat(orderValue(dineIn, "status")).isEqualTo("READY");

        pay(dineIn);
        action(dineIn, "complete", cashier).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists())
                .andExpect(jsonPath("$.items[0].kitchenStatus").value("SERVED"));
        assertThat(count("SELECT count(*) FROM cafe_tables WHERE id = ? AND is_dirty", table)).isEqualTo(1);

        long takeaway = createdId(takeaway(line(latteM, 1)));
        pay(takeaway);
        action(takeaway, "confirm", cashier).andExpect(status().isOk());
        advance(takeaway, "PREPARING", "READY");
        action(takeaway, "complete", cashier).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void unpaidOrderItemsCanBeEditedAndRemoved() throws Exception {
        JsonNode order = created(dineIn(newTable(), line(latteM, 1), line(latteS, 1, pearl)));
        long id = order.get("id").asLong();
        long first = order.get("items").get(0).get("id").asLong();
        long second = order.get("items").get(1).get("id").asLong();

        mvc.perform(patch("/api/pos/orders/{id}/items/{item}", id, first).header("Authorization", cashier)
                        .contentType("application/json").content("{\"quantity\":3,\"note\":\"ít đá\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3 * 55_000 + 56_000))
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.items[0].lineTotal").value(165_000))
                .andExpect(jsonPath("$.items[0].note").value("ít đá"));
        mvc.perform(patch("/api/pos/orders/{id}/items/{item}", id, first).header("Authorization", cashier)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/pos/orders/{id}/items/{item}", id, first).header("Authorization", cashier)
                        .contentType("application/json").content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest());

        mvc.perform(MockMvcRequestBuilders.delete("/api/pos/orders/{id}/items/{item}", id, second)
                        .header("Authorization", cashier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.total").value(165_000));
        assertThat(count("SELECT count(*) FROM order_item_options WHERE order_item_id = ?", second)).isZero();

        long other = createdId(takeaway(line(latteM, 1)));
        mvc.perform(MockMvcRequestBuilders.delete("/api/pos/orders/{id}/items/{item}", other, first)
                        .header("Authorization", cashier)).andExpect(status().isNotFound());
    }

    @Test
    void paidOrderCannotBeEdited() throws Exception {
        JsonNode order = created(dineIn(newTable(), line(latteM, 1)));
        long id = order.get("id").asLong();
        long item = order.get("items").get(0).get("id").asLong();
        pay(id);

        mvc.perform(patch("/api/pos/orders/{id}/items/{item}", id, item).header("Authorization", cashier)
                        .contentType("application/json").content("{\"quantity\":2}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_LOCKED"));
        mvc.perform(patch("/api/pos/orders/{id}/items/{item}", id, item).header("Authorization", cashier)
                        .contentType("application/json").content("{\"note\":\"đổi ghi chú\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_LOCKED"));
        mvc.perform(MockMvcRequestBuilders.delete("/api/pos/orders/{id}/items/{item}", id, item)
                        .header("Authorization", cashier))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_LOCKED"));
        assertThat(orderValue(id, "total")).isEqualTo("55000");
    }

    @Test
    void confirmingAnOrderWithoutItemsIsRejected() throws Exception {
        JsonNode order = created(dineIn(newTable(), line(latteM, 1)));
        long id = order.get("id").asLong();
        mvc.perform(MockMvcRequestBuilders.delete("/api/pos/orders/{id}/items/{item}", id,
                order.get("items").get(0).get("id").asLong()).header("Authorization", cashier)).andExpect(status().isOk());
        action(id, "confirm", cashier).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_EMPTY"));
    }

    @Test
    void extraItemsJoinAnOpenUnpaidOrder() throws Exception {
        long id = createdId(dineIn(newTable(), line(latteM, 1)));
        action(id, "confirm", cashier).andExpect(status().isOk());
        advance(id, "PREPARING");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", List.of(line(latteS, 1, pearl)));
        JsonNode result = tree(send("/api/pos/orders/" + id + "/items", cashier, body, UUID.randomUUID()).andExpect(status().isCreated()));

        assertThat(result.get("id").asLong()).isEqualTo(id);
        assertThat(result.get("items")).hasSize(2);
        assertThat(result.get("total").asLong()).isEqualTo(55_000 + 56_000);
        assertThat(result.get("items").get(1).get("kitchenStatus").asString()).isEqualTo("QUEUED");
    }

    @Test
    void extraItemsOnPaidOrReadyOrderOpenAFollowUpOrderAtTheSameTable() throws Exception {
        long table = newTable();
        long paid = createdId(dineIn(table, line(latteM, 1)));
        pay(paid);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", List.of(line(latteS, 2)));

        JsonNode child = tree(send("/api/pos/orders/" + paid + "/items", cashier, body, UUID.randomUUID()).andExpect(status().isCreated()));
        assertThat(child.get("id").asLong()).isNotEqualTo(paid);
        assertThat(child.get("parentOrderId").asLong()).isEqualTo(paid);
        assertThat(child.get("tableId").asLong()).isEqualTo(table);
        assertThat(child.get("status").asString()).isEqualTo("PENDING");
        assertThat(child.get("total").asLong()).isEqualTo(98_000);
        assertThat(orderValue(paid, "total")).isEqualTo("55000");

        long ready = createdId(dineIn(newTable(), line(latteM, 1)));
        action(ready, "confirm", cashier).andExpect(status().isOk());
        advance(ready, "PREPARING", "READY");
        JsonNode followUp = tree(send("/api/pos/orders/" + ready + "/items", cashier, body, UUID.randomUUID()).andExpect(status().isCreated()));
        assertThat(followUp.get("parentOrderId").asLong()).isEqualTo(ready);
        assertThat(orderValue(ready, "status")).isEqualTo("READY");
        assertThat(orderValue(ready, "total")).isEqualTo("55000");

        long takeawayPaid = createdId(takeaway(line(latteM, 1)));
        pay(takeawayPaid);
        send("/api/pos/orders/" + takeawayPaid + "/items", cashier, body, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_LOCKED"));

        advance(paid, "CONFIRMED", "PREPARING", "READY", "COMPLETED");
        send("/api/pos/orders/" + paid + "/items", cashier, body, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_LOCKED"));
    }

    @Test
    void creatingAndChangingOrdersNeedsOrderCreatePermission() throws Exception {
        long table = newTable();
        long id = createdId(dineIn(table, line(latteM, 1)));

        create(barista, dineIn(table, line(latteM, 1))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PERMISSION_DENIED"));
        create(null, dineIn(table, line(latteM, 1))).andExpect(status().isUnauthorized());
        action(id, "confirm", barista).andExpect(status().isForbidden());
        action(id, "complete", barista).andExpect(status().isForbidden());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("items", List.of(line(latteS, 1)));
        send("/api/pos/orders/" + id + "/items", barista, body, UUID.randomUUID()).andExpect(status().isForbidden());
        assertThat(orderValue(id, "status")).isEqualTo("PENDING");
        assertThat(count("SELECT count(*) FROM orders WHERE table_id = ?", table)).isEqualTo(1);
    }

    @Test
    void ordersCanBeListedAndReadByCashier() throws Exception {
        long table = newTable();
        long dineIn = createdId(dineIn(table, line(latteM, 1)));
        long takeaway = createdId(takeaway(line(latteS, 1)));
        action(dineIn, "confirm", cashier).andExpect(status().isOk());

        mvc.perform(get("/api/pos/orders").header("Authorization", cashier).param("status", "CONFIRMED")
                        .param("channel", "DINE_IN").param("q", orderValue(dineIn, "code").toLowerCase()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(dineIn)).andExpect(jsonPath("$.items[0].tableId").value(table));
        mvc.perform(get("/api/pos/orders").header("Authorization", cashier).param("channel", "TAKEAWAY")
                        .param("date", orderValue(takeaway, "business_date")).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items[0].queueNumber").exists());
        mvc.perform(get("/api/pos/orders").header("Authorization", cashier).param("q", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/pos/orders").header("Authorization", cashier).param("status", "NOPE"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/pos/orders/{id}", dineIn).header("Authorization", cashier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.history.length()").value(2)).andExpect(jsonPath("$.payments.length()").value(0));
        mvc.perform(get("/api/pos/orders/{id}", 999_999).header("Authorization", cashier)).andExpect(status().isNotFound());
        mvc.perform(get("/api/pos/orders")).andExpect(status().isUnauthorized());
    }

    @Test
    void realtimeMessageCarriesOnlyIdAndStatusAfterCommit() throws Exception {
        published.clear();
        long id = createdId(dineIn(newTable(), line(latteM, 1)));
        await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(published).hasSize(1));
        assertThat(published.getFirst()).isEqualTo(json.readTree("{\"id\":" + id + ",\"status\":\"PENDING\"}"));

        action(id, "confirm", cashier).andExpect(status().isOk());
        await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(published).hasSize(2));
        assertThat(published.get(1)).isEqualTo(json.readTree("{\"id\":" + id + ",\"status\":\"CONFIRMED\"}"));

        action(id, "confirm", cashier).andExpect(status().isConflict());
        action(id, "complete", cashier).andExpect(status().isConflict());
        Thread.sleep(300);
        assertThat(published).hasSize(2);
    }

    @Test
    void twoTerminalsConfirmingTheSameOrderLetExactlyOneWin() throws Exception {
        long id = createdId(dineIn(newTable(), line(latteM, 1)));
        published.clear();
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return action(id, "confirm", cashier).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get(30, TimeUnit.SECONDS));
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(orderValue(id, "status")).isEqualTo("CONFIRMED");
        assertThat(count("SELECT count(*) FROM order_status_history WHERE order_id = ? AND new_status = 'CONFIRMED'", id))
                .isEqualTo(1);
        await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(published).hasSize(1));
    }

    @Test
    void readyUnpaidOrderItemsCannotBeEditedOrRemoved() throws Exception {
        JsonNode order = created(dineIn(newTable(), line(latteM, 1)));
        long id = order.get("id").asLong();
        long item = order.get("items").get(0).get("id").asLong();
        action(id, "confirm", cashier).andExpect(status().isOk());
        advance(id, "PREPARING", "READY");

        mvc.perform(patch("/api/pos/orders/{id}/items/{item}", id, item).header("Authorization", cashier)
                        .contentType("application/json").content("{\"quantity\":2}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_LOCKED"));
        mvc.perform(MockMvcRequestBuilders.delete("/api/pos/orders/{id}/items/{item}", id, item)
                        .header("Authorization", cashier))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_LOCKED"));
        assertThat(orderValue(id, "total")).isEqualTo("55000");
    }

    @Test
    void lockedOrderAnswers409BeforeValidatingNewItems() throws Exception {
        long paid = createdId(takeaway(line(latteM, 1)));
        pay(paid);
        Map<String, Object> invalid = new LinkedHashMap<>();
        invalid.put("items", List.of(line(latteM, 1, foreignOption)));
        send("/api/pos/orders/" + paid + "/items", cashier, invalid, UUID.randomUUID()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_LOCKED"));

        long open = createdId(dineIn(newTable(), line(latteM, 1)));
        send("/api/pos/orders/" + open + "/items", cashier, invalid, UUID.randomUUID()).andExpect(status().isBadRequest());
    }

    @Test
    void missingPermissionAnswers403BeforeBodyValidation() throws Exception {
        long id = createdId(dineIn(newTable(), line(latteM, 1)));
        send("/api/pos/orders", barista, Map.of(), UUID.randomUUID()).andExpect(status().isForbidden());
        send("/api/pos/orders/" + id + "/items", barista, Map.of(), UUID.randomUUID()).andExpect(status().isForbidden());
        mvc.perform(patch("/api/pos/orders/{id}/items/{item}", id, 1).header("Authorization", barista)
                        .contentType("application/json").content("{\"quantity\":0}"))
                .andExpect(status().isForbidden());
        send("/api/pos/orders", cashier, Map.of(), UUID.randomUUID()).andExpect(status().isBadRequest());
    }
}

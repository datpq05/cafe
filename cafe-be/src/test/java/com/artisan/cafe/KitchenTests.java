package com.artisan.cafe;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CopyOnWriteArrayList;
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
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KitchenTests extends OrderTestBase {

    private static final String KITCHEN_TOPIC = "/topic/staff/kitchen";
    private static long brewVariant;
    private static long brewIngredient;
    private static long bakeVariant;
    private static String noKitchen;

    @Autowired
    @Qualifier("brokerChannel")
    ExecutorSubscribableChannel broker;

    private final List<String> published = new CopyOnWriteArrayList<>();
    private ChannelInterceptor spy;

    @BeforeEach
    void setUp() throws Exception {
        if (brewVariant == 0) {
            long category = fixtures.category("Kitchen");
            long brew = fixtures.product(category, "KBREW", "Cold brew");
            brewVariant = fixtures.variant(brew, "M", 50_000);
            brewIngredient = fixtures.ingredient("K-BEAN", "Hạt", "RAW", "g");
            fixtures.recipe(brewVariant, brewIngredient, new BigDecimal("20"), "ALL");
            long bake = fixtures.product(category, "KBAKE", "Bánh mì");
            bakeVariant = fixtures.variant(bake, "M", 30_000);
            owner.sql("UPDATE products SET station = 'BAKERY' WHERE id = ?").param(bake).update();
            long role = fixtures.role("NO_KITCHEN");
            fixtures.permission(role, "ORDER_CREATE", false);
            fixtures.employee("NOK-1", "khongpc", PASSWORD, null, "NO_KITCHEN");
            noKitchen = fixtures.token("khongpc", PASSWORD);
        }
        spy = new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                String dest = SimpMessageHeaderAccessor.getDestination(message.getHeaders());
                if ((ORDERS_TOPIC.equals(dest) || KITCHEN_TOPIC.equals(dest)) && message.getPayload() instanceof byte[] b) {
                    published.add(dest + " " + new String(b));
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

    private long confirmedOrder(Object... extra) throws Exception {
        long id = createdId(dineIn(newTable(), line(brewVariant, 2), line(bakeVariant, 1)));
        action(id, "confirm", cashier).andExpect(status().isOk());
        return id;
    }

    private long deductions(long orderId) {
        return count("SELECT count(*) FROM stock_movements m JOIN order_items i ON i.id = m.order_item_id "
                + "WHERE i.order_id = ? AND m.kind = 'SALE'", orderId);
    }

    @Test
    void startMovesAllItemsToPreparingAndDeductsStockOnce() throws Exception {
        long id = confirmedOrder();
        published.clear();
        JsonNode started = tree(action(id, "start", barista).andExpect(status().isOk()));
        assertThat(started.get("status").asString()).isEqualTo("PREPARING");
        assertThat(count("SELECT count(*) FROM order_items WHERE order_id = ? AND kitchen_status = 'PREPARING' "
                + "AND deducted_at IS NOT NULL", id)).isEqualTo(2);
        assertThat(deductions(id)).isEqualTo(1);
        await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(published)
                .anyMatch(m -> m.startsWith(KITCHEN_TOPIC) && m.contains("PREPARING") && !m.contains("total")));
        assertThat(published).anyMatch(m -> m.startsWith(ORDERS_TOPIC) && m.contains("PREPARING"));

        action(id, "ready", barista).andExpect(status().isOk());
        assertThat(orderValue(id, "status")).isEqualTo("READY");
        assertThat(count("SELECT count(*) FROM order_items WHERE order_id = ? AND kitchen_status = 'READY'", id))
                .isEqualTo(2);
        assertThat(deductions(id)).isEqualTo(1);
    }

    @Test
    void invalidTransitionsAreConflicts() throws Exception {
        long id = createdId(dineIn(newTable(), line(brewVariant, 1)));
        action(id, "start", barista).andExpect(status().isConflict());
        action(id, "confirm", cashier).andExpect(status().isOk());
        action(id, "ready", barista).andExpect(status().isConflict());
        action(id, "start", barista).andExpect(status().isOk());
        action(id, "start", barista).andExpect(status().isConflict());
        action(999_999_999L, "start", barista).andExpect(status().isNotFound());
    }

    @Test
    void staffWithoutKitchenUpdateGets403() throws Exception {
        long id = confirmedOrder();
        action(id, "start", noKitchen).andExpect(status().isForbidden());
        action(id, "ready", noKitchen).andExpect(status().isForbidden());
        mvc.perform(get("/api/pos/kitchen").header("Authorization", noKitchen)).andExpect(status().isForbidden());
        action(id, "start", null).andExpect(status().isUnauthorized());
        assertThat(orderValue(id, "status")).isEqualTo("CONFIRMED");
    }

    @Test
    void itemAddedAfterStartIsStartedAloneAndOnlyItIsDeducted() throws Exception {
        long id = createdId(dineIn(newTable(), line(brewVariant, 1)));
        action(id, "confirm", cashier).andExpect(status().isOk());
        action(id, "start", barista).andExpect(status().isOk());
        assertThat(deductions(id)).isEqualTo(1);

        send("/api/pos/orders/" + id + "/items", cashier,
                java.util.Map.of("items", List.of(line(brewVariant, 3))), java.util.UUID.randomUUID()).andExpect(status().isCreated());
        long late = owner.sql("SELECT max(id) FROM order_items WHERE order_id = ?").param(id).query(Long.class).single();
        assertThat(owner.sql("SELECT kitchen_status FROM order_items WHERE id = ?").param(late)
                .query(String.class).single()).isEqualTo("QUEUED");

        action(id, "items/" + late + "/start", noKitchen).andExpect(status().isForbidden());
        action(id, "items/" + late + "/start", barista).andExpect(status().isOk());
        assertThat(owner.sql("SELECT kitchen_status FROM order_items WHERE id = ?").param(late)
                .query(String.class).single()).isEqualTo("PREPARING");
        assertThat(deductions(id)).isEqualTo(2);
        action(id, "items/" + late + "/start", barista).andExpect(status().isConflict());
        action(id, "items/999999999/start", barista).andExpect(status().isNotFound());
    }

    @Test
    void queueGroupsByOrderFiltersByStationAndPutsOverdueFirst() throws Exception {
        long older = confirmedOrder();
        long newer = confirmedOrder();
        owner.sql("UPDATE order_items SET created_at = now() - interval '2 hours' WHERE order_id = ?")
                .param(older).update();

        JsonNode all = tree(mvc.perform(get("/api/pos/kitchen").header("Authorization", barista))
                .andExpect(status().isOk()));
        List<Long> ids = new ArrayList<>();
        all.forEach(o -> ids.add(o.get("orderId").asLong()));
        assertThat(ids).contains(older, newer);
        assertThat(ids.indexOf(older)).isLessThan(ids.indexOf(newer));
        JsonNode first = all.get(ids.indexOf(older));
        assertThat(first.get("overdue").asBoolean()).isTrue();
        assertThat(first.get("items")).hasSize(2);

        JsonNode bakery = tree(mvc.perform(get("/api/pos/kitchen?station=BAKERY").header("Authorization", barista))
                .andExpect(status().isOk()));
        bakery.forEach(o -> o.get("items").forEach(i -> assertThat(i.get("station").asString()).isEqualTo("BAKERY")));
        assertThat(bakery.size()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void twoTerminalsStartingTheSameOrderLetExactlyOneWinAndDeductOnce() throws Exception {
        long id = confirmedOrder();
        var pool = Executors.newFixedThreadPool(2);
        var go = new CountDownLatch(1);
        var ready = new CyclicBarrier(2);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (String token : List.of(barista, cashier)) {
                results.add(pool.submit(() -> {
                    ready.await();
                    go.await();
                    return action(id, "start", token).andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : results) {
                codes.add(f.get(30, TimeUnit.SECONDS));
            }
            assertThat(codes).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(orderValue(id, "status")).isEqualTo("PREPARING");
        assertThat(deductions(id)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM order_status_history WHERE order_id = ? AND new_status = 'PREPARING'", id))
                .isEqualTo(1);
    }

    @Test
    void twoTerminalsMarkingReadyLetExactlyOneWin() throws Exception {
        long id = confirmedOrder();
        action(id, "start", barista).andExpect(status().isOk());
        var pool = Executors.newFixedThreadPool(2);
        var go = new CountDownLatch(1);
        var ready = new CyclicBarrier(2);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (String token : List.of(barista, cashier)) {
                results.add(pool.submit(() -> {
                    ready.await();
                    go.await();
                    return action(id, "ready", token).andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : results) {
                codes.add(f.get(30, TimeUnit.SECONDS));
            }
            assertThat(codes).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("SELECT count(*) FROM order_status_history WHERE order_id = ? AND new_status = 'READY'", id))
                .isEqualTo(1);
    }

    @Test
    void twoTerminalsStartingTheSameLateItemLetExactlyOneWinAndDeductOnce() throws Exception {
        long id = createdId(dineIn(newTable(), line(brewVariant, 1)));
        action(id, "confirm", cashier).andExpect(status().isOk());
        action(id, "start", barista).andExpect(status().isOk());
        send("/api/pos/orders/" + id + "/items", cashier,
                java.util.Map.of("items", List.of(line(brewVariant, 1))), java.util.UUID.randomUUID()).andExpect(status().isCreated());
        long late = owner.sql("SELECT max(id) FROM order_items WHERE order_id = ?").param(id).query(Long.class).single();
        var pool = Executors.newFixedThreadPool(2);
        var go = new CountDownLatch(1);
        var ready = new CyclicBarrier(2);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (String token : List.of(barista, cashier)) {
                results.add(pool.submit(() -> {
                    ready.await();
                    go.await();
                    return action(id, "items/" + late + "/start", token).andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : results) {
                codes.add(f.get(30, TimeUnit.SECONDS));
            }
            assertThat(codes).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(deductions(id)).isEqualTo(2);
    }

    @Test
    void startingAnItemOfAReadyOrderIsAConflict() throws Exception {
        long id = createdId(dineIn(newTable(), line(brewVariant, 1)));
        action(id, "confirm", cashier).andExpect(status().isOk());
        action(id, "start", barista).andExpect(status().isOk());
        long item = owner.sql("SELECT max(id) FROM order_items WHERE order_id = ?").param(id).query(Long.class).single();
        action(id, "ready", barista).andExpect(status().isOk());
        var body = action(id, "items/" + item + "/start", barista).andExpect(status().isConflict());
        assertThat(body.andReturn().getResponse().getContentAsString()).contains("ORDER_INVALID_TRANSITION");
        assertThat(deductions(id)).isEqualTo(1);
    }

    @Test
    void readyOrderDisappearsFromQueueEvenWhenOverdue() throws Exception {
        long id = confirmedOrder();
        owner.sql("UPDATE order_items SET created_at = now() - interval '2 hours' WHERE order_id = ?")
                .param(id).update();

        action(id, "start", barista).andExpect(status().isOk());
        action(id, "ready", barista).andExpect(status().isOk());

        JsonNode all = tree(mvc.perform(get("/api/pos/kitchen").header("Authorization", barista))
                .andExpect(status().isOk()));
        List<Long> ids = new ArrayList<>();
        all.forEach(o -> ids.add(o.get("orderId").asLong()));
        assertThat(ids).doesNotContain(id);
    }
}

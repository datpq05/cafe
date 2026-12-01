package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TableAndSplitTests extends OrderTestBase {

    private static final String PIN = "246810";
    private static final String TABLES_TOPIC = "/topic/staff/tables";
    private static final String QUEUE_TOPIC = "/topic/public/queue";
    private static String managerCode;
    private static long managerId;

    @Autowired
    @Qualifier("brokerChannel")
    ExecutorSubscribableChannel broker;

    private final List<String> published = new CopyOnWriteArrayList<>();
    private ChannelInterceptor spy;

    @BeforeEach
    void setUp() {
        if (managerCode == null) {
            managerCode = Fixtures.unique("mgr");
            managerId = fixtures.employee(managerCode, managerCode, PASSWORD, PIN, "MANAGER");
        }
        spy = new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                String dest = SimpMessageHeaderAccessor.getDestination(message.getHeaders());
                if (dest != null && message.getPayload() instanceof byte[] b) {
                    published.add(dest + " " + new String(b));
                }
                return message;
            }
        };
        broker.addInterceptor(spy);
    }

    @AfterEach
    void tearDown() {
        broker.removeInterceptor(spy);
    }

    // ---------- Bàn ----------

    @Test
    void tableListShowsOpenOrdersAndCleaningFlow() throws Exception {
        long table = newTable();
        assertThat(tableState(table).get("state").asString()).isEqualTo("AVAILABLE");

        long order = createdId(dineIn(table, line(latteM, 2)));
        JsonNode occupied = tableState(table);
        assertThat(occupied.get("state").asString()).isEqualTo("OCCUPIED");
        assertThat(occupied.get("orders")).hasSize(1);
        assertThat(occupied.get("orders").get(0).get("id").asLong()).isEqualTo(order);
        assertThat(occupied.get("openTotal").asLong()).isEqualTo(110_000);

        post("/api/pos/tables/" + table + "/clean", null).andExpect(status().isConflict());

        action(order, "confirm", cashier).andExpect(status().isOk());
        advance(order, "PREPARING", "READY");
        pay(order);
        action(order, "complete", cashier).andExpect(status().isOk());
        assertThat(tableState(table).get("state").asString()).isEqualTo("CLEANING");

        post("/api/pos/tables/" + table + "/clean", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("AVAILABLE"));
        assertThat(tableState(table).get("state").asString()).isEqualTo("AVAILABLE");
        await().untilAsserted(() -> assertThat(published).anyMatch(m -> m.startsWith(TABLES_TOPIC)));
    }

    @Test
    void tableRoutesRequireOrderCreate() throws Exception {
        long table = newTable();
        mvc.perform(get("/api/pos/tables")).andExpect(status().isUnauthorized());
        String roleCode = Fixtures.unique("NOPERM");
        fixtures.role(roleCode);
        String code = Fixtures.unique("np");
        fixtures.employee(code, code, PASSWORD, null, roleCode);
        String token = fixtures.token(code, PASSWORD);
        mvc.perform(get("/api/pos/tables").header("Authorization", token)).andExpect(status().isForbidden());
        send("/api/pos/tables/" + table + "/clean", token, null, null).andExpect(status().isForbidden());
    }

    // ---------- Đặt bàn ----------

    @Test
    void reservationsRejectOverlapAndFollowTheStatusMachine() throws Exception {
        long table = newTable();
        OffsetDateTime start = OffsetDateTime.now().plusDays(1).withNano(0);
        long first = reservationId(table, start, start.plusHours(2));

        post("/api/pos/reservations", reservation(table, start.plusHours(1), start.plusHours(3)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TABLE_UNAVAILABLE"));
        post("/api/pos/reservations", reservation(table, start.plusHours(3), start.plusHours(2)))
                .andExpect(status().isBadRequest());
        // Giờ liền kề không trùng.
        long adjacent = reservationId(table, start.plusHours(2), start.plusHours(4));

        // Sửa giờ sang khung bị chiếm thì 409, sửa hợp lệ thì được.
        patchJson("/api/pos/reservations/" + adjacent, Map.of("startsAt", start.plusHours(1).toString()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TABLE_UNAVAILABLE"));
        patchJson("/api/pos/reservations/" + adjacent, Map.of("guests", 5, "guestName", "Khách mới"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.guests").value(5));

        patchJson("/api/pos/reservations/" + first, Map.of("status", "CANCELLED")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        // Đã hủy thì không đổi tiếp và nhả giờ cho người khác.
        patchJson("/api/pos/reservations/" + first, Map.of("status", "SEATED")).andExpect(status().isConflict());
        patchJson("/api/pos/reservations/" + first, Map.of("guests", 2)).andExpect(status().isConflict());
        reservationId(table, start, start.plusHours(2));

        patchJson("/api/pos/reservations/" + adjacent, Map.of("status", "SEATED")).andExpect(status().isOk());
        patchJson("/api/pos/reservations/" + adjacent, Map.of("status", "NO_SHOW")).andExpect(status().isConflict());
        patchJson("/api/pos/reservations/" + adjacent, Map.of()).andExpect(status().isBadRequest());
        patchJson("/api/pos/reservations/0", Map.of("status", "SEATED")).andExpect(status().isNotFound());

        mvc.perform(get("/api/pos/reservations?date=" + start.toLocalDate()).header("Authorization", cashier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void reservationOnInactiveTableIsRejected() throws Exception {
        long table = newTable();
        owner.sql("UPDATE cafe_tables SET is_active = false WHERE id = ?").param(table).update();
        OffsetDateTime start = OffsetDateTime.now().plusDays(2);
        post("/api/pos/reservations", reservation(table, start, start.plusHours(1)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TABLE_UNAVAILABLE"));
    }

    // ---------- Tách ----------

    @Test
    void splittingWholeLinesAndPartialQuantityKeepsTheTotalAndLinksTheChild() throws Exception {
        long table = newTable();
        long order = createdId(dineIn(table, line(latteM, 3, pearl), line(teaVariant, 1, sugar70)));
        long before = Long.parseLong(orderValue(order, "total"));
        JsonNode items = tree(get_("/api/pos/orders/" + order)).get("items");
        long latteLine = items.get(0).get("id").asLong();
        long teaLine = items.get(1).get("id").asLong();

        JsonNode result = tree(post("/api/pos/orders/" + order + "/split",
                Map.of("parts", List.of(Map.of("itemId", latteLine, "quantity", 1)), "itemIds", List.of(teaLine)))
                .andExpect(status().isOk()));
        long child = result.get("child").get("id").asLong();

        assertThat(result.get("child").get("tableId").asLong()).isEqualTo(table);
        assertThat(orderValue(child, "parent_order_id")).isEqualTo(String.valueOf(order));
        assertThat(Long.parseLong(orderValue(order, "total")) + Long.parseLong(orderValue(child, "total")))
                .isEqualTo(before);
        assertThat(count("SELECT quantity FROM order_items WHERE id = ?", latteLine)).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM order_items WHERE order_id = ?", child)).isEqualTo(2);
        // Dòng mới của phần tách mang cùng tùy chọn.
        assertThat(count("""
                SELECT count(*) FROM order_item_options o JOIN order_items i ON i.id = o.order_item_id
                WHERE i.order_id = ? AND o.option_value_id = ?""", child, pearl)).isEqualTo(1);
        assertThat(orderValue(child, "status")).isEqualTo("PENDING");
        await().untilAsserted(() -> assertThat(published)
                .anyMatch(m -> m.startsWith(ORDERS_TOPIC) && m.contains("\"id\":" + child)));
    }

    @Test
    void splitFollowsTheParentConfirmedStatus() throws Exception {
        long order = createdId(dineIn(newTable(), line(latteM, 2)));
        action(order, "confirm", cashier).andExpect(status().isOk());
        long item = firstItem(order);
        JsonNode result = tree(post("/api/pos/orders/" + order + "/split",
                Map.of("parts", List.of(Map.of("itemId", item, "quantity", 1)))).andExpect(status().isOk()));
        assertThat(result.get("child").get("status").asString()).isEqualTo("CONFIRMED");
    }

    @Test
    void splitRejectsBadRequestsStartedItemsAndUnpaidRules() throws Exception {
        long order = createdId(dineIn(newTable(), line(latteM, 2), line(teaVariant, 1, sugar70)));
        JsonNode items = tree(get_("/api/pos/orders/" + order)).get("items");
        long a = items.get(0).get("id").asLong();
        long b = items.get(1).get("id").asLong();

        post("/api/pos/orders/" + order + "/split", Map.of()).andExpect(status().isBadRequest());
        post("/api/pos/orders/" + order + "/split", Map.of("itemIds", List.of(a, b)))
                .andExpect(status().isBadRequest());
        post("/api/pos/orders/" + order + "/split", Map.of("itemIds", List.of(a, a)))
                .andExpect(status().isBadRequest());
        post("/api/pos/orders/" + order + "/split", Map.of("parts", List.of(Map.of("itemId", a, "quantity", 3))))
                .andExpect(status().isBadRequest());
        post("/api/pos/orders/" + order + "/split", Map.of("itemIds", List.of(999_999_999L)))
                .andExpect(status().isNotFound());

        long other = createdId(dineIn(newTable(), line(latteM, 1)));
        post("/api/pos/orders/" + order + "/split", Map.of("itemIds", List.of(firstItem(other))))
                .andExpect(status().isNotFound());

        action(order, "confirm", cashier).andExpect(status().isOk());
        advance(order, "PREPARING");
        post("/api/pos/orders/" + order + "/split", Map.of("itemIds", List.of(a)))
                .andExpect(status().isConflict());
    }

    @Test
    void takeawaySplitNotifiesTheQueueDisplay() throws Exception {
        long order = createdId(takeaway(line(latteM, 2)));
        post("/api/pos/orders/" + order + "/split",
                Map.of("parts", List.of(Map.of("itemId", firstItem(order), "quantity", 1))))
                .andExpect(status().isOk());
        await().untilAsserted(() -> assertThat(published).anyMatch(m -> m.startsWith(QUEUE_TOPIC)));
    }

    // ---------- Gộp ----------

    @Test
    void mergingMovesItemsAndCancelsTheEmptiedOrder() throws Exception {
        long table = newTable();
        long target = createdId(dineIn(table, line(latteM, 1)));
        long source = createdId(dineIn(table, line(teaVariant, 2, sugar100)));
        long expected = Long.parseLong(orderValue(target, "total")) + Long.parseLong(orderValue(source, "total"));

        post("/api/pos/orders/" + target + "/merge", Map.of("fromOrderId", source)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2));

        assertThat(Long.parseLong(orderValue(target, "total"))).isEqualTo(expected);
        assertThat(orderValue(source, "status")).isEqualTo("CANCELLED");
        assertThat(orderValue(source, "cancel_reason")).contains("Gộp");
        assertThat(orderValue(source, "total")).isEqualTo("0");
    }

    @Test
    void mergeRejectsPaidDifferentChannelAndSameOrder() throws Exception {
        long table = newTable();
        long target = createdId(dineIn(table, line(latteM, 1)));
        long paid = createdId(dineIn(table, line(latteM, 1)));
        long total = Long.parseLong(orderValue(paid, "total"));
        fixtures.pay(cashierId, paid, "CASH", total / 2, total / 2, cashShift);
        assertThat(orderValue(paid, "payment_status")).isEqualTo("UNPAID");
        post("/api/pos/orders/" + target + "/merge", Map.of("fromOrderId", paid)).andExpect(status().isConflict());
        post("/api/pos/orders/" + paid + "/merge", Map.of("fromOrderId", target)).andExpect(status().isConflict());

        long away = createdId(takeaway(line(latteM, 1)));
        post("/api/pos/orders/" + target + "/merge", Map.of("fromOrderId", away)).andExpect(status().isConflict());
        post("/api/pos/orders/" + target + "/merge", Map.of("fromOrderId", target)).andExpect(status().isBadRequest());
        post("/api/pos/orders/" + target + "/merge", Map.of("fromOrderId", 999_999_999L))
                .andExpect(status().isNotFound());

        long started = createdId(dineIn(table, line(latteM, 1)));
        action(started, "confirm", cashier).andExpect(status().isOk());
        advance(started, "PREPARING");
        post("/api/pos/orders/" + target + "/merge", Map.of("fromOrderId", started)).andExpect(status().isConflict());
    }

    // ---------- Chuyển bàn ----------

    @Test
    void movingTableRecordsTheMoveAndRejectsOccupiedOrTakeaway() throws Exception {
        long from = newTable();
        long to = newTable();
        long occupied = newTable();
        long order = createdId(dineIn(from, line(latteM, 1)));
        createdId(dineIn(occupied, line(latteM, 1)));

        post("/api/pos/orders/" + order + "/move", Map.of("tableId", occupied)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TABLE_UNAVAILABLE"));
        post("/api/pos/orders/" + order + "/move", Map.of("tableId", from)).andExpect(status().isBadRequest());
        post("/api/pos/orders/" + order + "/move", Map.of()).andExpect(status().isBadRequest());
        post("/api/pos/orders/" + order + "/move", Map.of("tableId", 999_999_999L)).andExpect(status().isNotFound());

        post("/api/pos/orders/" + order + "/move", Map.of("tableId", to)).andExpect(status().isOk())
                .andExpect(jsonPath("$.tableId").value(to));
        assertThat(count("SELECT count(*) FROM order_table_moves WHERE order_id = ? AND from_table_id = ? "
                + "AND to_table_id = ? AND moved_by = ?", order, from, to, cashierId)).isEqualTo(1);
        await().untilAsserted(() -> assertThat(published).anyMatch(m -> m.startsWith(TABLES_TOPIC)));

        long away = createdId(takeaway(line(latteM, 1)));
        post("/api/pos/orders/" + away + "/move", Map.of("tableId", newTable())).andExpect(status().isBadRequest());

        long inactive = newTable();
        owner.sql("UPDATE cafe_tables SET is_active = false WHERE id = ?").param(inactive).update();
        post("/api/pos/orders/" + order + "/move", Map.of("tableId", inactive)).andExpect(status().isConflict());
    }

    @Test
    void twoTerminalsMovingIntoTheSameEmptyTableLetExactlyOneWin() throws Exception {
        long target = newTable();
        long a = createdId(dineIn(newTable(), line(latteM, 1)));
        long b = createdId(dineIn(newTable(), line(latteM, 1)));

        List<Integer> codes = race(
                () -> post("/api/pos/orders/" + a + "/move", Map.of("tableId", target)),
                () -> post("/api/pos/orders/" + b + "/move", Map.of("tableId", target)));

        assertThat(codes).containsExactlyInAnyOrder(200, 409);
        assertThat(count("SELECT count(*) FROM orders WHERE table_id = ?", target)).isEqualTo(1);
    }

    @Test
    void movingIntoATableWithASeatedOrSoonBookedReservationIsBlocked() throws Exception {
        long order = createdId(dineIn(newTable(), line(latteM, 1)));
        long seated = newTable();
        long soon = newTable();
        long later = newTable();
        reserve(seated, "SEATED", "now() - interval '10 minutes'", "now() + interval '1 hour'");
        reserve(soon, "BOOKED", "now() + interval '30 minutes'", "now() + interval '2 hours'");
        reserve(later, "BOOKED", "now() + interval '90 minutes'", "now() + interval '3 hours'");

        post("/api/pos/orders/" + order + "/move", Map.of("tableId", seated)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TABLE_UNAVAILABLE"));
        post("/api/pos/orders/" + order + "/move", Map.of("tableId", soon)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TABLE_UNAVAILABLE"));
        post("/api/pos/orders/" + order + "/move", Map.of("tableId", later)).andExpect(status().isOk());
    }

    @Test
    void theTableLeftBehindWaitsForCleaningOnlyWhenNoOpenOrderRemains() throws Exception {
        long from = newTable();
        long shared = newTable();
        long first = createdId(dineIn(from, line(latteM, 1)));
        long second = createdId(dineIn(from, line(latteM, 1)));

        post("/api/pos/orders/" + first + "/move", Map.of("tableId", shared)).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM cafe_tables WHERE id = ? AND is_dirty", from)).isZero();

        published.clear();
        post("/api/pos/orders/" + second + "/cancel", Map.of("reason", "Dọn đơn")).andExpect(status().isOk());
        long third = createdId(dineIn(from, line(latteM, 1)));
        long empty = newTable();
        post("/api/pos/orders/" + third + "/move", Map.of("tableId", empty)).andExpect(status().isOk());

        assertThat(count("SELECT count(*) FROM cafe_tables WHERE id = ? AND is_dirty", from)).isEqualTo(1);
        assertThat(tableState(from).get("state").asString()).isEqualTo("CLEANING");
        await().untilAsserted(() -> assertThat(published)
                .anyMatch(m -> m.startsWith(TABLES_TOPIC) && m.contains("\"id\":" + from)));
        post("/api/pos/orders/" + createdId(dineIn(newTable(), line(latteM, 1))) + "/move",
                Map.of("tableId", from)).andExpect(status().isConflict());
    }

    @Test
    void theMoveIsAttributedToWhoeverPerformedIt() throws Exception {
        String code = Fixtures.unique("srv");
        long serverId = fixtures.employee(code, code, PASSWORD, null, "SERVER");
        String server = fixtures.token(code, PASSWORD);
        long from = newTable();
        long to = newTable();
        long order = createdId(dineIn(from, line(latteM, 1)));

        send("/api/pos/orders/" + order + "/move", server, Map.of("tableId", to), null).andExpect(status().isOk());

        assertThat(count("SELECT moved_by FROM order_table_moves WHERE order_id = ?", order)).isEqualTo(serverId);
        assertThat(serverId).isNotEqualTo(cashierId);
    }

    @Test
    void mergingIntoAPreparingOrderKeepsTheMovedItemsQueued() throws Exception {
        long table = newTable();
        long target = createdId(dineIn(table, line(latteM, 1)));
        action(target, "confirm", cashier).andExpect(status().isOk());
        advance(target, "PREPARING");
        long source = createdId(dineIn(table, line(teaVariant, 1, sugar70)));
        action(source, "confirm", cashier).andExpect(status().isOk());
        long moved = firstItem(source);

        post("/api/pos/orders/" + target + "/merge", Map.of("fromOrderId", source)).andExpect(status().isOk());

        assertThat(orderValue(target, "status")).isEqualTo("PREPARING");
        assertThat(owner.sql("SELECT order_id FROM order_items WHERE id = ?").param(moved).query(Long.class).single())
                .isEqualTo(target);
        assertThat(owner.sql("SELECT kitchen_status FROM order_items WHERE id = ?").param(moved)
                .query(String.class).single()).isEqualTo("QUEUED");
        assertThat(owner.sql("SELECT deducted_at IS NULL FROM order_items WHERE id = ?").param(moved)
                .query(Boolean.class).single()).isTrue();
    }

    @Test
    void cancellationsAreAuditedWithActorApproverAndBeforeAfterValues() throws Exception {
        long order = startedOrder(line(latteM, 1), line(latteS, 1));
        JsonNode items = tree(get_("/api/pos/orders/" + order)).get("items");
        long item = items.get(0).get("id").asLong();

        post(itemCancel(order, item), Map.of("reason", "Pha sai", "approvalToken", approve("order-item:" + item)))
                .andExpect(status().isOk());
        var itemAudit = owner.sql("""
                SELECT employee_id, old_value ->> 'kitchen_status', new_value ->> 'kitchen_status',
                       new_value ->> 'cancel_reason', new_value ->> 'cancel_approved_by', created_at
                FROM audit_log WHERE module = 'order_items' AND action = 'UPDATE' AND record_id = ?
                  AND new_value ->> 'kitchen_status' = 'CANCELLED'""").param(String.valueOf(item))
                .query((rs, i) -> List.of(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getTimestamp(6) != null)).single();
        assertThat(itemAudit).containsExactly(cashierId, "PREPARING", "CANCELLED", "Pha sai",
                String.valueOf(managerId), true);

        post("/api/pos/orders/" + order + "/cancel", Map.of("reason", "Khách bỏ về",
                "approvalToken", approve("order:" + order))).andExpect(status().isOk());
        var orderAudit = owner.sql("""
                SELECT employee_id, old_value ->> 'status', new_value ->> 'status', new_value ->> 'cancel_reason',
                       new_value ->> 'cancel_approved_by'
                FROM audit_log WHERE module = 'orders' AND action = 'UPDATE' AND record_id = ?
                  AND new_value ->> 'status' = 'CANCELLED'""").param(String.valueOf(order))
                .query((rs, i) -> List.of(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5))).single();
        assertThat(orderAudit).containsExactly(cashierId, "PREPARING", "CANCELLED", "Khách bỏ về",
                String.valueOf(managerId));
    }

    @Test
    void aLockedApproverCannotApproveSoTheStartedItemStaysUncancelled() throws Exception {
        // Chi tiết khóa 5 lần và 5 phút đã kiểm trong ApprovalTests; ở đây kiểm luồng hủy bị chặn theo.
        String code = Fixtures.unique("mgr");
        fixtures.employee(code, code, PASSWORD, PIN, "MANAGER");
        long order = startedOrder();
        long item = firstItem(order);
        Map<String, Object> wrong = Map.of("employeeCode", code, "pin", "000000", "permission", "ORDER_CANCEL",
                "target", "order-item:" + item);
        for (int attempt = 1; attempt <= 5; attempt++) {
            post("/api/pos/approvals", wrong).andExpect(status().is(attempt < 5 ? 403 : 423));
        }
        post("/api/pos/approvals", Map.of("employeeCode", code, "pin", PIN, "permission", "ORDER_CANCEL",
                "target", "order-item:" + item)).andExpect(status().isLocked());
        post(itemCancel(order, item), Map.of("reason", "Pha sai")).andExpect(status().isForbidden());
        assertThat(owner.sql("SELECT kitchen_status FROM order_items WHERE id = ?").param(item)
                .query(String.class).single()).isEqualTo("PREPARING");
    }

    // ---------- Hủy ----------

    @Test
    void cancellingAnItemNeedsAReasonAndOnlyStartedItemsNeedApproval() throws Exception {
        long order = createdId(dineIn(newTable(), line(latteM, 1), line(teaVariant, 1, sugar70)));
        long item = firstItem(order);
        post(itemCancel(order, item), Map.of()).andExpect(status().isBadRequest());
        post(itemCancel(order, item), Map.of("reason", "   ")).andExpect(status().isBadRequest());

        post(itemCancel(order, item), Map.of("reason", "Khách đổi ý")).andExpect(status().isOk());
        assertThat(owner.sql("SELECT kitchen_status FROM order_items WHERE id = ?").param(item)
                .query(String.class).single()).isEqualTo("CANCELLED");
        assertThat(owner.sql("SELECT cancel_reason FROM order_items WHERE id = ?").param(item)
                .query(String.class).single()).isEqualTo("Khách đổi ý");
        assertThat(owner.sql("SELECT cancel_approved_by FROM order_items WHERE id = ?").param(item)
                .query(Long.class).optional()).isEmpty();
        post(itemCancel(order, item), Map.of("reason", "Lần hai")).andExpect(status().isConflict());
    }

    @Test
    void cancellingAStartedItemNeedsManagerApprovalForThatItemOnly() throws Exception {
        long order = startedOrder();
        long item = firstItem(order);
        long other = createdId(dineIn(newTable(), line(latteM, 1)));

        post(itemCancel(order, item), Map.of("reason", "Pha sai")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APPROVAL_INVALID"));
        String forAnother = approve("order-item:" + (item + 1_000));
        post(itemCancel(order, item), Map.of("reason", "Pha sai", "approvalToken", forAnother))
                .andExpect(status().isForbidden());
        String wrongPermission = approve("ORDER_REFUND", "order-item:" + item);
        post(itemCancel(order, item), Map.of("reason", "Pha sai", "approvalToken", wrongPermission))
                .andExpect(status().isForbidden());

        String token = approve("order-item:" + item);
        post(itemCancel(order, item), Map.of("reason", "Pha sai", "approvalToken", token)).andExpect(status().isOk());
        assertThat(owner.sql("SELECT cancel_approved_by FROM order_items WHERE id = ?").param(item)
                .query(Long.class).single()).isEqualTo(managerId);
        assertThat(other).isPositive();
    }

    @Test
    void anApprovalTokenCannotBeUsedTwice() throws Exception {
        long order = startedOrder(line(latteM, 1), line(latteS, 1));
        JsonNode items = tree(get_("/api/pos/orders/" + order)).get("items");
        long first = items.get(0).get("id").asLong();
        long second = items.get(1).get("id").asLong();
        String token = approve("order-item:" + first);

        post(itemCancel(order, first), Map.of("reason", "Pha sai", "approvalToken", token))
                .andExpect(status().isOk());
        post(itemCancel(order, second), Map.of("reason", "Pha sai", "approvalToken", token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("APPROVAL_INVALID"));
        assertThat(owner.sql("SELECT kitchen_status FROM order_items WHERE id = ?").param(second)
                .query(String.class).single()).isNotEqualTo("CANCELLED");
    }

    @Test
    void theSameApprovalTokenUsedFromTwoTerminalsCancelsOnlyOnce() throws Exception {
        long order = startedOrder();
        long item = firstItem(order);
        String token = approve("order-item:" + item);
        var body = Map.of("reason", "Pha sai", "approvalToken", token);

        List<Integer> codes = race(() -> post(itemCancel(order, item), body), () -> post(itemCancel(order, item), body));

        assertThat(codes).containsOnlyOnce(200);
        assertThat(codes).noneMatch(c -> c >= 500);
        assertThat(count("SELECT count(*) FROM approval_tokens WHERE id = ?::uuid AND used_at IS NOT NULL", token))
                .isEqualTo(1);
    }

    @Test
    void cancellingAnOrderNeedsAReasonAndApprovalOnceStarted() throws Exception {
        long plain = createdId(dineIn(newTable(), line(latteM, 1)));
        post("/api/pos/orders/" + plain + "/cancel", Map.of()).andExpect(status().isBadRequest());
        post("/api/pos/orders/" + plain + "/cancel", Map.of("reason", "Khách bỏ về")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        post("/api/pos/orders/" + plain + "/cancel", Map.of("reason", "Lần hai")).andExpect(status().isConflict());

        long started = startedOrder();
        post("/api/pos/orders/" + started + "/cancel", Map.of("reason", "Khách bỏ về"))
                .andExpect(status().isForbidden());
        String token = approve("order:" + started);
        post("/api/pos/orders/" + started + "/cancel", Map.of("reason", "Khách bỏ về", "approvalToken", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(orderValue(started, "cancel_approved_by")).isEqualTo(String.valueOf(managerId));
        post("/api/pos/orders/" + started + "/cancel", Map.of("reason", "Lần ba", "approvalToken", token))
                .andExpect(status().isConflict());
    }

    @Test
    void aPaidOrderCannotBeCancelled() throws Exception {
        long order = createdId(dineIn(newTable(), line(latteM, 1)));
        pay(order);
        post("/api/pos/orders/" + order + "/cancel", Map.of("reason", "Nhầm")).andExpect(status().isConflict());
    }

    @Test
    void cancellingATakeawayOrderNotifiesTheQueueDisplay() throws Exception {
        long order = createdId(takeaway(line(latteM, 1)));
        post("/api/pos/orders/" + order + "/cancel", Map.of("reason", "Khách bỏ")).andExpect(status().isOk());
        await().untilAsserted(() -> assertThat(published).anyMatch(m -> m.startsWith(QUEUE_TOPIC)));
    }

    // ---------- Đồng thời ----------

    @Test
    void mergingInOppositeDirectionsAtOnceDoesNotDeadlock() throws Exception {
        long table = newTable();
        long a = createdId(dineIn(table, line(latteM, 1)));
        long b = createdId(dineIn(table, line(teaVariant, 1, sugar70)));
        long expected = Long.parseLong(orderValue(a, "total")) + Long.parseLong(orderValue(b, "total"));

        List<Integer> codes = race(
                () -> post("/api/pos/orders/" + a + "/merge", Map.of("fromOrderId", b)),
                () -> post("/api/pos/orders/" + b + "/merge", Map.of("fromOrderId", a)));

        assertThat(codes).containsExactlyInAnyOrder(200, 409);
        assertThat(count("SELECT count(*) FROM orders WHERE id IN (?, ?) AND status <> 'CANCELLED'", a, b))
                .isEqualTo(1);
        assertThat(count("SELECT coalesce(sum(total), 0) FROM orders WHERE id IN (?, ?)", a, b)).isEqualTo(expected);
    }

    @Test
    void splitAndMergeOnTheSameOrderAtOnceKeepEveryItemAndTheTotal() throws Exception {
        long table = newTable();
        long a = createdId(dineIn(table, line(latteM, 2), line(teaVariant, 1, sugar70)));
        long b = createdId(dineIn(table, line(latteS, 1)));
        long expected = Long.parseLong(orderValue(a, "total")) + Long.parseLong(orderValue(b, "total"));
        long part = firstItem(a);

        List<Integer> codes = race(
                () -> post("/api/pos/orders/" + a + "/split",
                        Map.of("parts", List.of(Map.of("itemId", part, "quantity", 1)))),
                () -> post("/api/pos/orders/" + a + "/merge", Map.of("fromOrderId", b)));

        assertThat(codes).containsExactly(200, 200);
        assertThat(count("""
                SELECT coalesce(sum(total), 0) FROM orders WHERE status <> 'CANCELLED'
                  AND (id IN (?, ?) OR parent_order_id = ?)""", a, b, a)).isEqualTo(expected);
        assertThat(count("""
                SELECT coalesce(sum(i.quantity), 0) FROM order_items i JOIN orders o ON o.id = i.order_id
                WHERE o.status <> 'CANCELLED' AND (o.id IN (?, ?) OR o.parent_order_id = ?)""", a, b, a))
                .isEqualTo(4);
    }

    // ---------- Hỗ trợ ----------

    private void reserve(long table, String status, String start, String end) {
        owner.sql("INSERT INTO table_reservations (table_id, guest_name, guests, starts_at, ends_at, status) "
                + "VALUES (?, 'Khách', 2, " + start + ", " + end + ", ?)").param(table).param(status).update();
    }

    private long startedOrder() throws Exception {
        return startedOrder(line(latteM, 1));
    }

    @SafeVarargs
    private long startedOrder(Map<String, Object>... lines) throws Exception {
        long order = createdId(dineIn(newTable(), lines));
        action(order, "confirm", cashier).andExpect(status().isOk());
        advance(order, "PREPARING");
        return order;
    }

    private List<Integer> race(ResultActionsCall first, ResultActionsCall second)
            throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var go = new CountDownLatch(1);
        var ready = new CyclicBarrier(2);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (var call : List.of(first, second)) {
                results.add(pool.submit(() -> {
                    ready.await();
                    go.await();
                    return call.run().andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : results) {
                codes.add(f.get(30, TimeUnit.SECONDS));
            }
            return codes;
        } finally {
            pool.shutdownNow();
        }
    }

    @FunctionalInterface
    interface ResultActionsCall {

        ResultActions run() throws Exception;
    }

    private long firstItem(long order) {
        return owner.sql("SELECT min(id) FROM order_items WHERE order_id = ?").param(order).query(Long.class).single();
    }

    private static String itemCancel(long order, long item) {
        return "/api/pos/orders/" + order + "/items/" + item + "/cancel";
    }

    private String approve(String target) throws Exception {
        return approve("ORDER_CANCEL", target);
    }

    private String approve(String permission, String target) throws Exception {
        JsonNode result = tree(post("/api/pos/approvals", Map.of("employeeCode", managerCode, "pin", PIN,
                "permission", permission, "target", target)));
        return result.get("approvalToken").asString();
    }

    private ResultActions post(String path, Object body) throws Exception {
        return send(path, cashier, body, UUID.randomUUID());
    }

    private ResultActions get_(String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", cashier));
    }

    private ResultActions patchJson(String path, Object body) throws Exception {
        return mvc.perform(patch(path).header("Authorization", cashier).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private JsonNode tableState(long table) throws Exception {
        JsonNode all = tree(get_("/api/pos/tables").andExpect(status().isOk()));
        for (JsonNode row : all) {
            if (row.get("id").asLong() == table) {
                return row;
            }
        }
        throw new AssertionError("Bàn không có trong danh sách: " + table);
    }

    private static Map<String, Object> reservation(long table, OffsetDateTime start, OffsetDateTime end) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tableId", table);
        body.put("guestName", "Khách đặt bàn");
        body.put("guestPhone", "0900000000");
        body.put("guests", 3);
        body.put("startsAt", start.toString());
        body.put("endsAt", end.toString());
        return body;
    }

    private long reservationId(long table, OffsetDateTime start, OffsetDateTime end) throws Exception {
        return tree(post("/api/pos/reservations", reservation(table, start, end)).andExpect(status().isCreated()))
                .get("id").asLong();
    }
}

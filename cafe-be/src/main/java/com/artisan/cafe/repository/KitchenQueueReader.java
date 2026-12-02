package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.KitchenStatus;
import com.artisan.cafe.common.enums.OrderChannel;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Chỉ đọc hàng chờ pha chế từ v_kitchen_queue. */
@Component
@RequiredArgsConstructor
public class KitchenQueueReader {

    private final JdbcClient jdbc;

    public List<QueueRow> find(String station) {
        return jdbc.sql("""
                SELECT i.order_id, q.id, q.code, q.channel, q.table_code, q.queue_number, q.product_name, q.variant_name,
                       q.quantity, q.station, q.kitchen_status, q.note, q.created_at, q.overdue, q.options,
                       o.cup_name, o.pickup_at
                FROM v_kitchen_queue q JOIN order_items i ON i.id = q.id
                JOIN orders o ON o.id = i.order_id
                WHERE o.status IN ('CONFIRMED', 'PREPARING')
                  AND q.kitchen_status IN ('QUEUED', 'PREPARING')
                  AND (CAST(:station AS text) IS NULL OR q.station = CAST(:station AS text))
                """)
                .param("station", station)
                .query((r, n) -> new QueueRow(r.getLong("order_id"), r.getLong("id"), r.getString("code"),
                        OrderChannel.valueOf(r.getString("channel")), r.getString("table_code"),
                        (Integer) r.getObject("queue_number"), r.getString("product_name"),
                        r.getString("variant_name"), r.getInt("quantity"), r.getString("station"),
                        KitchenStatus.valueOf(r.getString("kitchen_status")), r.getString("note"),
                        r.getObject("created_at", OffsetDateTime.class), r.getBoolean("overdue"),
                        r.getString("options"), r.getString("cup_name"), r.getObject("pickup_at", OffsetDateTime.class)))
                .list();
    }

    @Getter
    @AllArgsConstructor
    public static final class QueueRow {

        private final long orderId;
        private final long id;
        private final String code;
        private final OrderChannel channel;
        private final String tableCode;
        private final Integer queueNumber;
        private final String productName;
        private final String variantName;
        private final int quantity;
        private final String station;
        private final KitchenStatus kitchenStatus;
        private final String note;
        private final OffsetDateTime createdAt;
        private final boolean overdue;
        private final String options;
        private final String cupName;
        private final OffsetDateTime pickupAt;
    }
}

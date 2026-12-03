package com.artisan.cafe.repository;

import com.artisan.cafe.dto.response.PublicQueueResponse;
import com.artisan.cafe.dto.response.PublicQueueResponse.ServingOrder;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PublicOrderReader {

    private final JdbcClient jdbc;

    public String areaName(long tableId) {
        return jdbc.sql("SELECT a.name FROM cafe_tables t JOIN areas a ON a.id = t.area_id WHERE t.id = :id")
                .param("id", tableId).query(String.class).optional().orElse(null);
    }

    /** Số đơn đã xác nhận hoặc đang pha, vào trước đơn này trong ngày. */
    public long ordersAhead(long orderId, LocalDate businessDate) {
        return jdbc.sql("""
                        SELECT count(*) FROM orders
                        WHERE business_date = :date AND id < :id AND status IN ('CONFIRMED', 'PREPARING')""")
                .param("date", businessDate).param("id", orderId).query(Long.class).single();
    }

    /** Chỉ số gọi của đơn mang đi hôm nay: READY là đang gọi, CONFIRMED và PREPARING là đang pha. */
    public PublicQueueResponse queue() {
        return jdbc.sql("""
                        SELECT o.queue_number, o.status,
                               CASE WHEN o.status = 'READY' THEN ARRAY(
                                   SELECT CASE WHEN char_length(i.product_name) > 40
                                               THEN left(i.product_name, 39) || '…' ELSE i.product_name END
                                   FROM order_items i
                                   WHERE i.order_id = o.id AND i.kitchen_status <> 'CANCELLED'
                                   GROUP BY i.product_name ORDER BY min(i.id)
                                   LIMIT 3
                               ) END AS item_names
                        FROM orders o
                        WHERE o.queue_number IS NOT NULL AND o.business_date = business_date()
                          AND o.status IN ('READY', 'CONFIRMED', 'PREPARING')
                        ORDER BY o.queue_number""")
                .query(rs -> {
                    List<Integer> serving = new ArrayList<>();
                    List<Integer> preparing = new ArrayList<>();
                    List<ServingOrder> details = new ArrayList<>();
                    while (rs.next()) {
                        int number = rs.getInt("queue_number");
                        if ("READY".equals(rs.getString("status"))) {
                            serving.add(number);
                            details.add(new ServingOrder(number, List.of((String[]) rs.getArray("item_names").getArray())));
                        } else {
                            preparing.add(number);
                        }
                    }
                    return new PublicQueueResponse(serving, preparing, details);
                });
    }
}

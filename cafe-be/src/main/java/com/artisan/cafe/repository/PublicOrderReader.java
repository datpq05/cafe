package com.artisan.cafe.repository;

import com.artisan.cafe.dto.response.PublicQueueResponse;
import java.time.LocalDate;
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
        return new PublicQueueResponse(numbers(List.of("READY")), numbers(List.of("CONFIRMED", "PREPARING")));
    }

    private List<Integer> numbers(List<String> statuses) {
        return jdbc.sql("SELECT queue_number FROM orders WHERE channel = 'TAKEAWAY' AND business_date = business_date()"
                        + " AND queue_number IS NOT NULL AND status IN (:statuses) ORDER BY queue_number")
                .param("statuses", statuses).query(Integer.class).list();
    }
}

package com.artisan.cafe.repository;

import java.time.LocalDate;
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
}

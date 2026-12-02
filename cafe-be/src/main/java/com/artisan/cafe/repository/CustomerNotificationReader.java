package com.artisan.cafe.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CustomerNotificationReader {
    private final JdbcClient jdbc;

    public long unreadCount(long customerId) {
        return jdbc.sql("SELECT count(*) FROM notifications WHERE customer_id = :id AND read_at IS NULL")
                .param("id", customerId).query(Long.class).single();
    }
}

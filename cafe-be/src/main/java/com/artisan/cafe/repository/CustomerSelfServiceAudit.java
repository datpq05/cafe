package com.artisan.cafe.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CustomerSelfServiceAudit {
    private final JdbcClient jdbc;

    public void log(long customerId, String action, String ip) {
        jdbc.sql("SELECT log_customer_self_service(:customerId, :action, :ip)")
                .param("customerId", customerId).param("action", action).param("ip", ip)
                .query((rs, row) -> 1).single();
    }
}

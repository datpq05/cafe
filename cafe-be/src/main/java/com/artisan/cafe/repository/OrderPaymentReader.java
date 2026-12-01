package com.artisan.cafe.repository;

import java.time.OffsetDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Chỉ đọc thanh toán của đơn; ghi tiền thuộc tính năng thanh toán. */
@Component
@RequiredArgsConstructor
public class OrderPaymentReader {

    private final JdbcClient jdbc;

    public List<PaymentRow> findByOrder(long orderId) {
        return jdbc.sql("SELECT id, method, amount, status, paid_at FROM payments WHERE order_id = :id ORDER BY id")
                .param("id", orderId)
                .query((row, i) -> new PaymentRow(row.getLong("id"), row.getString("method"), row.getLong("amount"),
                        row.getString("status"), row.getObject("paid_at", OffsetDateTime.class)))
                .list();
    }

    /** Đã có tiền thu, đang chờ hoặc đã hoàn: đơn không còn tách hoặc gộp được (D10). */
    public boolean hasMoney(long orderId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM payments WHERE order_id = :id AND status IN ('PAID', 'PENDING', 'REFUNDED'))")
                .param("id", orderId).query(Boolean.class).single();
    }

    @Getter
    @AllArgsConstructor
    public static final class PaymentRow {

        private final long id;
        private final String method;
        private final long amount;
        private final String status;
        private final OffsetDateTime paidAt;
    }
}

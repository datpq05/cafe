package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.dto.response.InvoiceSummaryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import java.sql.Date;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class InvoiceReader {

    private final JdbcClient jdbc;

    public PageResponse<InvoiceSummaryResponse> search(String q, LocalDate date, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(size, 1, 100);
        String pattern = q == null || q.isBlank() ? null
                : "%" + q.trim().toLowerCase().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        Date sqlDate = date == null ? null : Date.valueOf(date);

        String where = """
                WHERE (CAST(:date AS date) IS NULL OR o.business_date = CAST(:date AS date))
                  AND (CAST(:q AS text) IS NULL
                       OR lower(o.code) LIKE :q ESCAPE '!'
                       OR lower(coalesce(o.guest_name, '')) LIKE :q ESCAPE '!'
                       OR coalesce(o.guest_phone, '') LIKE :q ESCAPE '!'
                       OR lower(coalesce(t.code, '')) LIKE :q ESCAPE '!')
                """;

        long total = jdbc.sql("""
                SELECT count(*)
                FROM orders o
                LEFT JOIN cafe_tables t ON t.id = o.table_id
                """ + where)
                .param("date", sqlDate, Types.DATE)
                .param("q", pattern, Types.VARCHAR)
                .query(Long.class).single();

        List<InvoiceSummaryResponse> rows = jdbc.sql("""
                SELECT o.id, o.code, o.business_date, o.channel, t.code AS table_code,
                       o.guest_name, o.guest_phone, o.status, o.payment_status, o.total,
                       coalesce((SELECT sum(p.amount) FROM payments p WHERE p.order_id = o.id AND p.status IN ('PAID', 'REFUNDED')), 0) AS paid_total,
                       coalesce((SELECT sum(r.amount) FROM payment_refunds r JOIN payments p ON p.id = r.payment_id WHERE p.order_id = o.id), 0) AS refunded_total,
                       o.created_at, o.completed_at
                FROM orders o
                LEFT JOIN cafe_tables t ON t.id = o.table_id
                """ + where + """
                ORDER BY o.created_at DESC, o.id DESC
                LIMIT :limit OFFSET :offset
                """)
                .param("date", sqlDate, Types.DATE)
                .param("q", pattern, Types.VARCHAR)
                .param("limit", safeSize)
                .param("offset", safePage * safeSize)
                .query((row, i) -> new InvoiceSummaryResponse(
                        row.getLong("id"),
                        row.getString("code"),
                        row.getObject("business_date", LocalDate.class),
                        OrderChannel.valueOf(row.getString("channel")),
                        row.getString("table_code"),
                        row.getString("guest_name"),
                        row.getString("guest_phone"),
                        OrderStatus.valueOf(row.getString("status")),
                        PaymentStatus.valueOf(row.getString("payment_status")),
                        row.getLong("total"),
                        row.getLong("paid_total"),
                        row.getLong("refunded_total"),
                        row.getObject("created_at", OffsetDateTime.class),
                        row.getObject("completed_at", OffsetDateTime.class)))
                .list();

        return new PageResponse<>(new PageImpl<>(rows, PageRequest.of(safePage, safeSize), total), rows);
    }
}

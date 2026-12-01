package com.artisan.cafe.repository;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Chỉ đọc sơ đồ bàn từ {@code v_table_status} kèm đơn đang mở. */
@Component
@RequiredArgsConstructor
public class TableStatusReader {

    private static final String TABLES = """
            SELECT id, code, area, seats, state, coalesce(order_count, 0) AS order_count,
                   coalesce(open_total, 0) AS open_total, since
            FROM v_table_status WHERE CAST(:id AS bigint) IS NULL OR id = :id ORDER BY area, code""";
    private static final String ORDERS = """
            SELECT id, table_id, code, channel, status, payment_status, total FROM orders
            WHERE table_id IS NOT NULL AND status NOT IN ('COMPLETED', 'CANCELLED')
              AND (CAST(:id AS bigint) IS NULL OR table_id = :id) ORDER BY id""";

    private final JdbcClient jdbc;

    public List<TableRow> findAll() {
        return tables(null);
    }

    public Optional<TableRow> findById(long id) {
        return tables(id).stream().findFirst();
    }

    public List<OpenOrderRow> openOrders(Long tableId) {
        return jdbc.sql(ORDERS).param("id", tableId, Types.BIGINT)
                .query((row, i) -> new OpenOrderRow(row.getLong("id"), row.getLong("table_id"), row.getString("code"),
                        row.getString("channel"), row.getString("status"), row.getString("payment_status"),
                        row.getLong("total")))
                .list();
    }

    private List<TableRow> tables(Long id) {
        return jdbc.sql(TABLES).param("id", id, Types.BIGINT)
                .query((row, i) -> new TableRow(row.getLong("id"), row.getString("code"), row.getString("area"),
                        row.getInt("seats"), row.getString("state"), row.getLong("order_count"),
                        row.getLong("open_total"), row.getObject("since", OffsetDateTime.class)))
                .list();
    }

    @Getter
    @AllArgsConstructor
    public static final class TableRow {

        private final long id;
        private final String code;
        private final String area;
        private final int seats;
        private final String state;
        private final long orderCount;
        private final long openTotal;
        private final OffsetDateTime since;
    }

    @Getter
    @AllArgsConstructor
    public static final class OpenOrderRow {

        private final long id;
        private final long tableId;
        private final String code;
        private final String channel;
        private final String status;
        private final String paymentStatus;
        private final long total;
    }
}

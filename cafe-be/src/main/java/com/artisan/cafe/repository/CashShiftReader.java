package com.artisan.cafe.repository;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Đọc tổng hợp tiền két tạm tính (qua hàm SECURITY DEFINER expected_cash) và danh sách đơn tại chỗ chưa thu. */
@Component
@RequiredArgsConstructor
public class CashShiftReader {

    private final JdbcClient jdbc;

    public ShiftBreakdown breakdown(long shiftId) {
        return jdbc.sql("""
                SELECT expected_cash(:id) AS expected_cash,
                       coalesce((SELECT sum(amount) FROM payments WHERE cash_shift_id = :id AND method = 'CASH' AND status IN ('PAID', 'REFUNDED')), 0) AS cash_sales,
                       coalesce((SELECT sum(amount) FROM payment_refunds WHERE cash_shift_id = :id), 0) AS cash_refunds,
                       coalesce((SELECT sum(amount) FROM cash_transactions WHERE cash_shift_id = :id AND direction = 'IN'), 0) AS cash_in,
                       coalesce((SELECT sum(amount) FROM cash_transactions WHERE cash_shift_id = :id AND direction = 'OUT'), 0) AS cash_out
                """)
                .param("id", shiftId)
                .query((row, i) -> new ShiftBreakdown(
                        row.getLong("expected_cash"),
                        row.getLong("cash_sales"),
                        row.getLong("cash_refunds"),
                        row.getLong("cash_in"),
                        row.getLong("cash_out")))
                .single();
    }

    public List<UnpaidOrderRow> unpaidDineInOrders() {
        return jdbc.sql("""
                SELECT o.id, o.code, t.code AS table_code, o.status, o.payment_status, o.total
                FROM orders o
                LEFT JOIN cafe_tables t ON t.id = o.table_id
                WHERE o.channel = 'DINE_IN'
                  AND o.status NOT IN ('COMPLETED', 'CANCELLED')
                  AND o.payment_status NOT IN ('PAID', 'REFUNDED')
                ORDER BY o.id
                """)
                .query((row, i) -> new UnpaidOrderRow(
                        row.getLong("id"),
                        row.getString("code"),
                        row.getString("table_code"),
                        row.getString("status"),
                        row.getString("payment_status"),
                        row.getLong("total")))
                .list();
    }

    @Getter
    @AllArgsConstructor
    public static final class ShiftBreakdown {
        private final long expectedCash;
        private final long cashSales;
        private final long cashRefunds;
        private final long cashIn;
        private final long cashOut;
    }

    @Getter
    @AllArgsConstructor
    public static final class UnpaidOrderRow {
        private final long id;
        private final String code;
        private final String tableCode;
        private final String status;
        private final String paymentStatus;
        private final long total;
    }
}

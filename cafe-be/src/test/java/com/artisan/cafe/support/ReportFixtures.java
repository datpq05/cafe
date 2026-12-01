package com.artisan.cafe.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;

/** Bộ tạo dữ liệu đối soát độc lập cho báo cáo, quỹ và lãi lỗ. */
public final class ReportFixtures {

    private final String url;
    private final String user;
    private final String password;

    public ReportFixtures(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public long createOrder(String channel, Long tableId, Long customerId, long createdBy,
                            LocalDate businessDate) throws SQLException {
        String code = "RF-" + UUID.randomUUID().toString().substring(0, 8);
        try (Connection c = conn()) {
            Integer queueNumber = null;
            if ("TAKEAWAY".equals(channel)) {
                try (PreparedStatement qp = c.prepareStatement("SELECT next_queue_number(?)")) {
                    qp.setObject(1, businessDate);
                    try (ResultSet rs = qp.executeQuery()) {
                        rs.next();
                        queueNumber = rs.getInt(1);
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement("""
                    INSERT INTO orders (code, business_date, channel, table_id, queue_number, customer_id, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    RETURNING id""")) {
                ps.setString(1, code);
                ps.setObject(2, businessDate);
                ps.setString(3, channel);
                if (tableId == null) {
                    ps.setNull(4, java.sql.Types.BIGINT);
                } else {
                    ps.setLong(4, tableId);
                }
                if (queueNumber == null) {
                    ps.setNull(5, java.sql.Types.INTEGER);
                } else {
                    ps.setInt(5, queueNumber);
                }
                if (customerId == null) {
                    ps.setNull(6, java.sql.Types.BIGINT);
                } else {
                    ps.setLong(6, customerId);
                }
                ps.setLong(7, createdBy);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getLong(1);
                }
            }
        }
    }

    public long addOrderItem(long orderId, long variantId, int qty) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("""
                     INSERT INTO order_items (order_id, variant_id, product_name, variant_name,
                                              station, quantity, base_price)
                     VALUES (?, ?, 'temp', 'temp', 'BAR', ?, 0)
                     RETURNING id""")) {
            ps.setLong(1, orderId);
            ps.setLong(2, variantId);
            ps.setInt(3, qty);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public void applyManualDiscount(long orderId, long amount, long approvedBy) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("""
                     INSERT INTO order_discounts (order_id, kind, reason, amount, approved_by)
                     VALUES (?, 'MANUAL', 'Giảm test', ?, ?)""")) {
            ps.setLong(1, orderId);
            ps.setLong(2, amount);
            ps.setLong(3, approvedBy);
            ps.executeUpdate();
        }
    }

    public void confirmOrder(long orderId) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("UPDATE orders SET status = 'CONFIRMED' WHERE id = ?")) {
            ps.setLong(1, orderId);
            ps.executeUpdate();
        }
    }

    public void completeOrder(long orderId) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("UPDATE orders SET status = ? WHERE id = ?")) {
            for (String next : new String[]{"PREPARING", "READY", "COMPLETED"}) {
                ps.setString(1, next);
                ps.setLong(2, orderId);
                ps.executeUpdate();
            }
        }
    }

    public long openCashShift(String register, long employeeId, long openingCash) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("""
                     INSERT INTO cash_shifts (register, opened_by, opening_cash)
                     VALUES (?, ?, ?)
                     RETURNING id""")) {
            ps.setString(1, register);
            ps.setLong(2, employeeId);
            ps.setLong(3, openingCash);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public long addPayment(long orderId, String method, long amount, Long cashShiftId,
                           long receivedBy) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("""
                     INSERT INTO payments (order_id, method, amount, tendered, status, cash_shift_id,
                                           paid_at, received_by)
                     VALUES (?, ?, ?, ?, 'PAID', ?, now(), ?)
                     RETURNING id""")) {
            ps.setLong(1, orderId);
            ps.setString(2, method);
            ps.setLong(3, amount);
            if ("CASH".equals(method)) {
                ps.setLong(4, amount);
                ps.setLong(5, cashShiftId);
            } else {
                ps.setNull(4, java.sql.Types.BIGINT);
                ps.setNull(5, java.sql.Types.BIGINT);
            }
            ps.setLong(6, receivedBy);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public long addRefund(long paymentId, String method, long amount, Long cashShiftId,
                          long approvedBy, String reason) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("""
                     INSERT INTO payment_refunds (payment_id, method, amount, reason, cash_shift_id,
                                                  approved_by, created_by)
                     VALUES (?, ?, ?, ?, ?, ?, ?)
                     RETURNING id""")) {
            ps.setLong(1, paymentId);
            ps.setString(2, method);
            ps.setLong(3, amount);
            ps.setString(4, reason);
            if ("CASH".equals(method)) {
                ps.setLong(5, cashShiftId);
            } else {
                ps.setNull(5, java.sql.Types.BIGINT);
            }
            ps.setLong(6, approvedBy);
            ps.setLong(7, approvedBy);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private Connection conn() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }
}

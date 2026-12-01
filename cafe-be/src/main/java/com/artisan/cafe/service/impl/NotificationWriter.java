package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.NotificationKind;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.model.Order;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Tạo thông báo khách hàng trong transaction và phát tin realtime sau commit (FR-004). */
@Component
@RequiredArgsConstructor
public class NotificationWriter {

    private final JdbcClient jdbc;
    private final AfterCommitPublisher publisher;

    @Transactional(propagation = Propagation.MANDATORY)
    public void onOrderStatus(Order order) {
        if (order.getCustomerId() == null) {
            return;
        }
        long cid = order.getCustomerId();
        OrderStatus st = order.getStatus();
        if (st == OrderStatus.CONFIRMED || st == OrderStatus.PREPARING || st == OrderStatus.READY) {
            String title = switch (st) {
                case CONFIRMED -> "Đơn " + order.getCode() + " đã xác nhận";
                case PREPARING -> "Đơn " + order.getCode() + " đang được pha chế";
                case READY -> "Đơn " + order.getCode() + " đã sẵn sàng";
                default -> "Cập nhật đơn hàng";
            };
            insertAndPublish(cid, NotificationKind.ORDER, title,
                    "Trạng thái đơn hiện tại: " + st.name(), "/orders/" + order.getId(),
                    order.getId(), st.name());
        } else if (st == OrderStatus.COMPLETED && order.getPaymentStatus() == PaymentStatus.PAID) {
            notifyPointsIfEarned(cid, order.getId(), order.getCode());
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void onPaymentPaid(Order order, long amount) {
        if (order.getCustomerId() == null) {
            return;
        }
        long cid = order.getCustomerId();
        insertAndPublish(cid, NotificationKind.PAYMENT,
                "Thanh toán thành công",
                "Đơn " + order.getCode() + " đã thanh toán " + amount + "đ",
                "/orders/" + order.getId(),
                order.getId(), "PAID");
        if (order.getStatus() == OrderStatus.COMPLETED) {
            notifyPointsIfEarned(cid, order.getId(), order.getCode());
        }
    }

    @Transactional
    public int notifyExpiringVouchers() {
        List<ExpiringRow> rows = jdbc.sql("""
                        SELECT rr.id, rr.customer_id, r.name
                        FROM reward_redemptions rr
                        JOIN rewards r ON r.id = rr.reward_id
                        WHERE rr.used_at IS NULL
                          AND rr.expires_at > now()
                          AND rr.expires_at <= now() + interval '3 days'
                          AND NOT EXISTS (
                              SELECT 1 FROM notifications n
                              WHERE n.customer_id = rr.customer_id
                                AND n.kind = 'VOUCHER'
                                AND n.link = '/vouchers/' || rr.id
                          )""")
                .query((rs, i) -> new ExpiringRow(
                        rs.getLong("id"), rs.getLong("customer_id"), rs.getString("name")))
                .list();
        for (ExpiringRow row : rows) {
            insertAndPublish(row.customerId(), NotificationKind.VOUCHER,
                    "Phiếu quà sắp hết hạn",
                    "Phiếu quà \"" + row.rewardName() + "\" sẽ hết hạn trong 3 ngày tới",
                    "/vouchers/" + row.id(),
                    row.id(), "VOUCHER_EXPIRING");
        }
        return rows.size();
    }

    private void notifyPointsIfEarned(long customerId, long orderId, String orderCode) {
        Long pts = jdbc.sql("SELECT points FROM points_ledger WHERE order_id = :oid AND kind = 'EARN'")
                .param("oid", orderId).query(Long.class).optional().orElse(0L);
        if (pts != null && pts > 0L) {
            insertAndPublish(customerId, NotificationKind.LOYALTY,
                    "Cộng điểm thành viên",
                    "Bạn được cộng " + pts + " điểm từ đơn " + orderCode,
                    "/loyalty",
                    orderId, "POINTS_EARNED");
        }
    }

    private void insertAndPublish(long customerId, NotificationKind kind, String title, String body, String link,
                                  long refId, String event) {
        jdbc.sql("""
                        INSERT INTO notifications (customer_id, kind, title, body, link)
                        VALUES (:cid, :kind, :title, :body, :link)""")
                .param("cid", customerId)
                .param("kind", kind.name())
                .param("title", title)
                .param("body", body)
                .param("link", link)
                .update();
        publisher.publish("/topic/customer/" + customerId, refId, event);
    }

    private static final class ExpiringRow {
        private final long id;
        private final long customerId;
        private final String rewardName;

        private ExpiringRow(long id, long customerId, String rewardName) {
            this.id = id;
            this.customerId = customerId;
            this.rewardName = rewardName;
        }

        private long id() { return id; }
        private long customerId() { return customerId; }
        private String rewardName() { return rewardName; }
    }
}

package com.artisan.cafe.repository;

import com.artisan.cafe.dto.response.FavoriteProductResponse;
import com.artisan.cafe.dto.response.NotificationResponse;
import com.artisan.cafe.dto.response.ProductReviewResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CustomerEngagementReader {

    private final JdbcClient jdbc;

    public List<FavoriteProductResponse> listFavorites(long customerId) {
        return jdbc.sql("""
                        SELECT f.product_id, p.sku, p.name, p.image_url, p.status, f.created_at
                        FROM customer_favorites f
                        JOIN products p ON p.id = f.product_id
                        WHERE f.customer_id = :cid
                        ORDER BY f.created_at DESC, f.product_id DESC""")
                .param("cid", customerId)
                .query(CustomerEngagementReader::mapFavorite).list();
    }

    public boolean productExists(long productId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM products WHERE id = :pid)")
                .param("pid", productId).query(Boolean.class).single();
    }

    public void addFavorite(long customerId, long productId) {
        jdbc.sql("""
                        INSERT INTO customer_favorites (customer_id, product_id)
                        VALUES (:cid, :pid)
                        ON CONFLICT (customer_id, product_id) DO NOTHING""")
                .param("cid", customerId).param("pid", productId).update();
    }

    public void removeFavorite(long customerId, long productId) {
        jdbc.sql("DELETE FROM customer_favorites WHERE customer_id = :cid AND product_id = :pid")
                .param("cid", customerId).param("pid", productId).update();
    }

    public List<NotificationResponse> listNotifications(long customerId) {
        return jdbc.sql("""
                        SELECT id, kind, title, body, link, read_at, created_at
                        FROM notifications
                        WHERE customer_id = :cid
                        ORDER BY created_at DESC, id DESC""")
                .param("cid", customerId)
                .query(CustomerEngagementReader::mapNotification).list();
    }

    public void markNotificationsRead(long customerId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            jdbc.sql("UPDATE notifications SET read_at = now() WHERE customer_id = :cid AND read_at IS NULL")
                    .param("cid", customerId).update();
            return;
        }
        jdbc.sql("""
                        UPDATE notifications SET read_at = now()
                        WHERE customer_id = :cid AND id = ANY(:ids) AND read_at IS NULL""")
                .param("cid", customerId)
                .param("ids", ids.toArray(Long[]::new))
                .update();
    }

    public boolean canReviewProductInOrder(long customerId, long orderId, long productId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM orders o
                            JOIN order_items oi ON oi.order_id = o.id
                            JOIN product_variants pv ON pv.id = oi.variant_id
                            WHERE o.id = :oid
                              AND o.customer_id = :cid
                              AND o.status = 'COMPLETED'
                              AND oi.kitchen_status <> 'CANCELLED'
                              AND pv.product_id = :pid
                        )""")
                .param("oid", orderId)
                .param("cid", customerId)
                .param("pid", productId)
                .query(Boolean.class).single();
    }

    public ProductReviewResponse insertReview(long customerId, long productId, long orderId, int rating, String comment) {
        return jdbc.sql("""
                        INSERT INTO product_reviews (product_id, customer_id, order_id, rating, comment)
                        VALUES (:pid, :cid, :oid, :rating, :comment)
                        RETURNING id, product_id, order_id, rating, comment, created_at""")
                .param("pid", productId)
                .param("cid", customerId)
                .param("oid", orderId)
                .param("rating", rating)
                .param("comment", comment)
                .query((rs, i) -> {
                    ProductReviewResponse r = new ProductReviewResponse();
                    r.setId(rs.getLong("id"));
                    r.setProductId(rs.getLong("product_id"));
                    r.setOrderId(rs.getLong("order_id"));
                    r.setRating(rs.getInt("rating"));
                    r.setComment(rs.getString("comment"));
                    r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
                    return r;
                }).single();
    }

    private static FavoriteProductResponse mapFavorite(ResultSet rs, int rowNum) throws SQLException {
        FavoriteProductResponse f = new FavoriteProductResponse();
        f.setProductId(rs.getLong("product_id"));
        f.setSku(rs.getString("sku"));
        f.setName(rs.getString("name"));
        f.setImageUrl(rs.getString("image_url"));
        f.setStatus(rs.getString("status"));
        f.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        return f;
    }

    private static NotificationResponse mapNotification(ResultSet rs, int rowNum) throws SQLException {
        NotificationResponse n = new NotificationResponse();
        n.setId(rs.getLong("id"));
        n.setKind(rs.getString("kind"));
        n.setTitle(rs.getString("title"));
        n.setBody(rs.getString("body"));
        n.setLink(rs.getString("link"));
        n.setReadAt(rs.getObject("read_at", OffsetDateTime.class));
        n.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        return n;
    }
}

package com.artisan.cafe.repository;

import com.artisan.cafe.dto.request.UpdateTiersRequest.TierItemRequest;
import com.artisan.cafe.dto.response.MembershipTierResponse;
import com.artisan.cafe.dto.response.PointsHistoryResponse;
import com.artisan.cafe.dto.response.VoucherResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LoyaltyReader {

    private final JdbcClient jdbc;

    public List<MembershipTierResponse> allTiers() {
        return jdbc.sql("SELECT id, code, name, min_spent, discount_percent FROM membership_tiers ORDER BY min_spent ASC, id ASC")
                .query(LoyaltyReader::mapTier).list();
    }

    public void updateTiers(List<TierItemRequest> items) {
        for (TierItemRequest t : items) {
            jdbc.sql("""
                            UPDATE membership_tiers
                            SET name = :name, min_spent = :minSpent, discount_percent = :pct
                            WHERE code = :code""")
                    .param("name", t.getName().trim())
                    .param("minSpent", t.getMinSpent())
                    .param("pct", t.getDiscountPercent())
                    .param("code", t.getCode().trim().toUpperCase())
                    .update();
        }
    }

    public List<PointsHistoryResponse> pointsHistory(long customerId) {
        return jdbc.sql("""
                        SELECT pl.id, pl.customer_id, pl.order_id, o.code AS order_code,
                               pl.kind, pl.points, pl.reason, pl.created_by, pl.created_at
                        FROM points_ledger pl
                        LEFT JOIN orders o ON o.id = pl.order_id
                        WHERE pl.customer_id = :cid
                        ORDER BY pl.created_at DESC, pl.id DESC""")
                .param("cid", customerId)
                .query(LoyaltyReader::mapPointsHistory).list();
    }

    public VoucherResponse redeemReward(long customerId, long rewardId) {
        long redemptionId = jdbc.sql("""
                        INSERT INTO reward_redemptions (reward_id, customer_id, expires_at)
                        VALUES (:rewardId, :custId, now())
                        RETURNING id""")
                .param("rewardId", rewardId)
                .param("custId", customerId)
                .query(Long.class).single();
        return findVoucherById(redemptionId);
    }

    public List<VoucherResponse> vouchers(long customerId) {
        return jdbc.sql(VOUCHER_SELECT + " WHERE rr.customer_id = :cid ORDER BY rr.created_at DESC, rr.id DESC")
                .param("cid", customerId)
                .query(LoyaltyReader::mapVoucher).list();
    }

    public VoucherResponse findVoucherById(long redemptionId) {
        return jdbc.sql(VOUCHER_SELECT + " WHERE rr.id = :id")
                .param("id", redemptionId)
                .query(LoyaltyReader::mapVoucher).single();
    }

    public void adjustPoints(long customerId, long points, String reason, long staffId) {
        jdbc.sql("""
                        INSERT INTO points_ledger (customer_id, kind, points, reason, created_by)
                        VALUES (:cid, 'ADJUST', :pts, :reason, :staffId)""")
                .param("cid", customerId)
                .param("pts", points)
                .param("reason", reason)
                .param("staffId", staffId)
                .update();
    }

    public boolean rewardHasRedemptions(long rewardId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM reward_redemptions WHERE reward_id = :id)")
                .param("id", rewardId).query(Boolean.class).single();
    }

    private static final String VOUCHER_SELECT = """
            SELECT rr.id, rr.reward_id, r.name AS reward_name, r.kind AS reward_kind, r.value AS reward_value,
                   rr.code, rr.expires_at, rr.used_order_id, rr.used_at, rr.created_at
            FROM reward_redemptions rr
            JOIN rewards r ON r.id = rr.reward_id
            """;

    private static MembershipTierResponse mapTier(ResultSet rs, int rowNum) throws SQLException {
        MembershipTierResponse t = new MembershipTierResponse();
        t.setId(rs.getLong("id"));
        t.setCode(rs.getString("code"));
        t.setName(rs.getString("name"));
        t.setMinSpent(rs.getLong("min_spent"));
        t.setDiscountPercent(rs.getInt("discount_percent"));
        return t;
    }

    private static PointsHistoryResponse mapPointsHistory(ResultSet rs, int rowNum) throws SQLException {
        PointsHistoryResponse p = new PointsHistoryResponse();
        p.setId(rs.getLong("id"));
        p.setCustomerId(rs.getLong("customer_id"));
        p.setOrderId(rs.getObject("order_id", Long.class));
        p.setOrderCode(rs.getString("order_code"));
        p.setKind(rs.getString("kind"));
        p.setPoints(rs.getLong("points"));
        p.setReason(rs.getString("reason"));
        p.setCreatedBy(rs.getObject("created_by", Long.class));
        p.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        return p;
    }

    private static VoucherResponse mapVoucher(ResultSet rs, int rowNum) throws SQLException {
        VoucherResponse v = new VoucherResponse();
        v.setId(rs.getLong("id"));
        v.setRewardId(rs.getLong("reward_id"));
        v.setRewardName(rs.getString("reward_name"));
        v.setRewardKind(rs.getString("reward_kind"));
        v.setRewardValue(rs.getObject("reward_value", Long.class));
        v.setCode(rs.getObject("code", java.util.UUID.class));
        v.setExpiresAt(rs.getObject("expires_at", OffsetDateTime.class));
        v.setUsedOrderId(rs.getObject("used_order_id", Long.class));
        v.setUsedAt(rs.getObject("used_at", OffsetDateTime.class));
        v.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        return v;
    }
}

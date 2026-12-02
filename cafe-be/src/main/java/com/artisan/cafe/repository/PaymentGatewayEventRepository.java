package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.GatewayEventOutcome;
import com.artisan.cafe.model.PaymentGatewayEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentGatewayEventRepository extends JpaRepository<PaymentGatewayEvent, Long> {

    boolean existsByPaymentIdAndOutcome(long paymentId, GatewayEventOutcome outcome);

    @Query(value = """
            SELECT EXISTS (
              SELECT 1 FROM payment_gateway_events e
              WHERE e.payment_id = :paymentId
                AND e.kind = 'REFUND'
                AND e.outcome = 'NEEDS_REVIEW'
                AND NOT EXISTS (
                  SELECT 1 FROM payment_gateway_events c
                  WHERE c.payment_id = e.payment_id
                    AND c.kind = 'REFUND'
                    AND c.outcome IN ('APPLIED', 'REJECTED')
                    AND c.payload ->> 'requestId' = e.payload ->> 'requestId'
                )
            )
            """, nativeQuery = true)
    boolean hasUnresolvedRefund(@Param("paymentId") long paymentId);

    @Query(value = """
            SELECT * FROM payment_gateway_events e
            WHERE e.outcome = 'NEEDS_REVIEW'
              AND (e.kind <> 'REFUND' OR NOT EXISTS (
                SELECT 1 FROM payment_gateway_events c
                WHERE c.payment_id = e.payment_id
                  AND c.kind = 'REFUND'
                  AND c.outcome IN ('APPLIED', 'REJECTED')
                  AND c.payload ->> 'requestId' = e.payload ->> 'requestId'
              ))
            ORDER BY e.created_at DESC, e.id DESC
            """,
            countQuery = """
            SELECT count(*) FROM payment_gateway_events e
            WHERE e.outcome = 'NEEDS_REVIEW'
              AND (e.kind <> 'REFUND' OR NOT EXISTS (
                SELECT 1 FROM payment_gateway_events c
                WHERE c.payment_id = e.payment_id
                  AND c.kind = 'REFUND'
                  AND c.outcome IN ('APPLIED', 'REJECTED')
                  AND c.payload ->> 'requestId' = e.payload ->> 'requestId'
              ))
            """,
            nativeQuery = true)
    Page<PaymentGatewayEvent> findUnresolvedNeedsReview(Pageable pageable);
}

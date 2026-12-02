package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.model.Payment;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByOrderIdOrderByIdAsc(long orderId);

    Optional<Payment> findByProviderTxnRef(String providerTxnRef);

    @Query("SELECT p.orderId FROM Payment p WHERE p.providerTxnRef = :txnRef")
    Optional<Long> findOrderIdByProviderTxnRef(@Param("txnRef") String txnRef);

    @Query("SELECT p.orderId FROM Payment p WHERE p.id = :id")
    Optional<Long> findOrderIdById(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.providerTxnRef = :txnRef")
    Optional<Payment> findForUpdateByProviderTxnRef(@Param("txnRef") String txnRef);

    @Query("SELECT coalesce(sum(p.amount), 0) FROM Payment p WHERE p.orderId = :orderId AND p.status IN :statuses")
    long sumAmountByOrderIdAndStatusIn(@Param("orderId") long orderId,
                                       @Param("statuses") Collection<PaymentStatus> statuses);

    @Query("SELECT p FROM Payment p WHERE p.orderId = :orderId AND p.provider IS NOT NULL AND p.status = 'PENDING'")
    Optional<Payment> findPendingGatewayByOrderId(@Param("orderId") long orderId);

    @Query(value = """
            SELECT id FROM payments
            WHERE provider IS NOT NULL AND status = 'PENDING' AND expires_at IS NOT NULL AND expires_at <= :cutoff
            ORDER BY id LIMIT :batch
            """, nativeQuery = true)
    List<Long> findExpiredPendingGatewayIds(@Param("cutoff") OffsetDateTime cutoff, @Param("batch") int batch);

    /** Đọc và khóa không chờ cho tác vụ hết hạn (chỉ gọi sau khi đã khóa order hoặc trong batch tách từng giao dịch). */
    @Query(value = "SELECT * FROM payments WHERE id = :id AND status = 'PENDING' FOR UPDATE SKIP LOCKED", nativeQuery = true)
    Optional<Payment> lockPendingSkipLocked(@Param("id") long id);
}

package com.artisan.cafe.repository;

import com.artisan.cafe.model.PaymentRefund;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, Long> {

    List<PaymentRefund> findByPaymentIdOrderByIdAsc(long paymentId);

    List<PaymentRefund> findByPaymentIdInOrderByIdAsc(List<Long> paymentIds);

    @Query("SELECT coalesce(sum(r.amount), 0) FROM PaymentRefund r WHERE r.paymentId = :paymentId")
    long sumAmountByPaymentId(@Param("paymentId") long paymentId);
}

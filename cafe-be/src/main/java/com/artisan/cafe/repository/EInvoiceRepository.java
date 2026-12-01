package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.EInvoiceStatus;
import com.artisan.cafe.model.EInvoice;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EInvoiceRepository extends JpaRepository<EInvoice, Long> {

    boolean existsByOrderIdAndAdjustsIdIsNull(long orderId);

    List<EInvoice> findByStatusOrderByIdAsc(EInvoiceStatus status);

    @Query("""
            SELECT e FROM EInvoice e
            WHERE (:status IS NULL OR e.status = :status)
              AND (:orderId IS NULL OR e.orderId = :orderId)
            ORDER BY e.id DESC""")
    Page<EInvoice> search(@Param("status") EInvoiceStatus status,
                          @Param("orderId") Long orderId,
                          Pageable pageable);

    Optional<EInvoice> findFirstByOrderIdAndAdjustsIdIsNull(long orderId);
}

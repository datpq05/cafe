package com.artisan.cafe.repository;

import com.artisan.cafe.model.Order;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    /** Đọc FOR UPDATE để hai máy đổi trạng thái cùng đơn phải xếp hàng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.guestToken = :token")
    Optional<Order> findForUpdateByGuestToken(@Param("token") UUID token);

    @Override
    @EntityGraph(attributePaths = "table")
    Page<Order> findAll(Specification<Order> spec, Pageable pageable);

    @EntityGraph(attributePaths = "table")
    Optional<Order> findWithTableById(long id);

    @EntityGraph(attributePaths = "table")
    Optional<Order> findWithTableByGuestToken(UUID guestToken);

    /** Đơn web và QR chưa nhân viên xác nhận, chưa trả, quá hạn; hàng đang bị máy khác khóa thì bỏ qua. */
    @Query(value = """
            SELECT * FROM orders WHERE source IN ('WEB', 'QR') AND status = 'PENDING' AND payment_status IN ('UNPAID', 'FAILED')
              AND created_at < :cutoff ORDER BY id LIMIT :batch FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<Order> lockExpiredWebOrders(@Param("cutoff") OffsetDateTime cutoff, @Param("batch") int batch);
}

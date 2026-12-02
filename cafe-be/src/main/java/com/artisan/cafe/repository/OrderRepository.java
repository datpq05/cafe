package com.artisan.cafe.repository;

import com.artisan.cafe.model.Order;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Collection;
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
import org.springframework.data.jpa.repository.Modifying;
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

    @EntityGraph(attributePaths = "table")
    List<Order> findByCustomerIdOrderByCreatedAtDescIdDesc(long customerId);

    @EntityGraph(attributePaths = "table")
    Optional<Order> findWithTableByIdAndCustomerId(long id, long customerId);

    @EntityGraph(attributePaths = "table")
    @Query("""
            SELECT o FROM Order o
            WHERE o.customerId = :customerId
               OR (o.customerId IS NULL AND :phone IS NOT NULL AND o.guestPhone = :phone)
            ORDER BY o.createdAt DESC, o.id DESC""")
    List<Order> findAllForCustomer(@Param("customerId") long customerId, @Param("phone") String phone);

    @EntityGraph(attributePaths = "table")
    @Query("""
            SELECT o FROM Order o
            WHERE o.id = :id
              AND (o.customerId = :customerId OR (o.customerId IS NULL AND :phone IS NOT NULL AND o.guestPhone = :phone))""")
    Optional<Order> findWithTableByIdForCustomer(@Param("id") long id,
                                                 @Param("customerId") long customerId,
                                                 @Param("phone") String phone);

    /** Khóa các đơn vãng lai đang mở cùng số điện thoại để tự động gắn vào tài khoản khách. */
    @Query(value = """
            SELECT * FROM orders
            WHERE customer_id IS NULL AND guest_phone = :phone
              AND payment_status = 'UNPAID'
              AND status NOT IN ('COMPLETED', 'CANCELLED')
            ORDER BY id FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<Order> lockClaimableGuestOrdersByPhone(@Param("phone") String phone);

    /** Đơn web và QR chưa nhân viên xác nhận, chưa trả, quá hạn; hàng đang bị máy khác khóa thì bỏ qua. */
    @Query(value = """
            SELECT * FROM orders WHERE source IN ('WEB', 'QR') AND status = 'PENDING' AND payment_status IN ('UNPAID', 'FAILED')
              AND created_at < :cutoff ORDER BY id LIMIT :batch FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<Order> lockExpiredWebOrders(@Param("cutoff") OffsetDateTime cutoff, @Param("batch") int batch);

    long countByTableIdAndStatusNotIn(Long tableId, Collection<com.artisan.cafe.common.enums.OrderStatus> statuses);

    /** Đổi bàn không qua entity vì {@code table_id} chỉ đổi theo luồng chuyển bàn; trigger ghi {@code order_table_moves}. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE orders SET table_id = :tableId WHERE id = :id", nativeQuery = true)
    int moveTable(@Param("id") long id, @Param("tableId") long tableId);
}

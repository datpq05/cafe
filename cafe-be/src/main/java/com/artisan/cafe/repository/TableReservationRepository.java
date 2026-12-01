package com.artisan.cafe.repository;

import com.artisan.cafe.model.TableReservation;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TableReservationRepository extends JpaRepository<TableReservation, Long>,
        JpaSpecificationExecutor<TableReservation> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM TableReservation r WHERE r.id = :id")
    Optional<TableReservation> findForUpdate(@Param("id") long id);

    @EntityGraph(attributePaths = "table")
    Optional<TableReservation> findWithTableById(long id);

    @Override
    @EntityGraph(attributePaths = "table")
    Page<TableReservation> findAll(Specification<TableReservation> spec, Pageable pageable);

    /** Khung giờ nửa mở như ràng buộc EXCLUDE của database: giờ liền kề không trùng. */
    @Query("""
            SELECT COUNT(r) > 0 FROM TableReservation r WHERE r.table.id = :tableId AND r.id <> :excludeId
              AND r.status IN (com.artisan.cafe.common.enums.ReservationStatus.BOOKED,
                               com.artisan.cafe.common.enums.ReservationStatus.SEATED)
              AND r.startsAt < :endsAt AND r.endsAt > :startsAt""")
    boolean overlaps(@Param("tableId") long tableId, @Param("startsAt") OffsetDateTime startsAt,
                     @Param("endsAt") OffsetDateTime endsAt, @Param("excludeId") long excludeId);

    /** Có người đang ngồi, hoặc lịch BOOKED bắt đầu trước {@code horizon} và chưa kết thúc: không chuyển đơn vào bàn. */
    @Query("""
            SELECT COUNT(r) > 0 FROM TableReservation r WHERE r.table.id = :tableId AND r.endsAt > :now
              AND (r.status = com.artisan.cafe.common.enums.ReservationStatus.SEATED
                   OR r.status = com.artisan.cafe.common.enums.ReservationStatus.BOOKED AND r.startsAt < :horizon)""")
    boolean blocksMove(@Param("tableId") long tableId, @Param("now") OffsetDateTime now,
                       @Param("horizon") OffsetDateTime horizon);
}

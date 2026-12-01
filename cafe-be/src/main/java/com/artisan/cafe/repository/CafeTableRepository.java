package com.artisan.cafe.repository;

import com.artisan.cafe.model.CafeTable;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CafeTableRepository extends JpaRepository<CafeTable, Long> {

    Optional<CafeTable> findByQrToken(UUID qrToken);

    /** Khóa bàn để hai máy cùng chuyển hoặc dọn một bàn phải xếp hàng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM CafeTable t WHERE t.id = :id")
    Optional<CafeTable> findForUpdate(@Param("id") long id);

    /** Cờ chờ dọn do database quản lý nên không ghi qua entity. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE cafe_tables SET is_dirty = false WHERE id = :id", nativeQuery = true)
    int markClean(@Param("id") long id);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE cafe_tables SET is_dirty = true WHERE id = :id", nativeQuery = true)
    int markDirty(@Param("id") long id);
}

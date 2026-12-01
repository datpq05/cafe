package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.CashShiftStatus;
import com.artisan.cafe.model.CashShift;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CashShiftRepository extends JpaRepository<CashShift, Long> {

    Optional<CashShift> findByRegisterAndStatus(String register, CashShiftStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM CashShift s WHERE s.id = :id")
    Optional<CashShift> findForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM CashShift s WHERE s.register = :register AND s.status = 'OPEN'")
    Optional<CashShift> findOpenForUpdate(@Param("register") String register);
}

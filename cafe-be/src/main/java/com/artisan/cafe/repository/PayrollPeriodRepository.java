package com.artisan.cafe.repository;

import com.artisan.cafe.model.PayrollPeriod;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayrollPeriodRepository extends JpaRepository<PayrollPeriod, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pp FROM PayrollPeriod pp WHERE pp.id = :id")
    Optional<PayrollPeriod> findForUpdate(@Param("id") long id);

    Optional<PayrollPeriod> findByPeriodMonth(LocalDate periodMonth);

    List<PayrollPeriod> findAllByOrderByPeriodMonthDesc();
}

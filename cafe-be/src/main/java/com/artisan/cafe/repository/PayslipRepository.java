package com.artisan.cafe.repository;

import com.artisan.cafe.model.Payslip;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayslipRepository extends JpaRepository<Payslip, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ps FROM Payslip ps WHERE ps.id = :id")
    Optional<Payslip> findForUpdate(@Param("id") long id);

    List<Payslip> findByPeriodIdOrderByEmployeeIdAsc(long periodId);

    Optional<Payslip> findByPeriodIdAndEmployeeId(long periodId, long employeeId);
}

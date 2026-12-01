package com.artisan.cafe.repository;

import com.artisan.cafe.model.ShiftAssignment;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ShiftAssignmentRepository extends JpaRepository<ShiftAssignment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sa FROM ShiftAssignment sa WHERE sa.id = :id")
    Optional<ShiftAssignment> findForUpdate(long id);

    List<ShiftAssignment> findByEmployeeIdAndWorkDateAndStatusNot(long employeeId, LocalDate workDate, String status);
}

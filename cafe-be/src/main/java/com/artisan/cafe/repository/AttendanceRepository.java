package com.artisan.cafe.repository;

import com.artisan.cafe.model.Attendance;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Attendance a WHERE a.id = :id")
    Optional<Attendance> findForUpdate(long id);

    Optional<Attendance> findFirstByEmployeeIdAndCheckOutIsNullOrderByCheckInDesc(long employeeId);

    List<Attendance> findByWorkDateAndStatusOrderByCheckInAsc(LocalDate workDate, String status);
}

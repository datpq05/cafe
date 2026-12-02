package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.AdvanceRequestStatus;
import com.artisan.cafe.model.AdvanceRequest;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdvanceRequestRepository extends JpaRepository<AdvanceRequest, Long> {

    Page<AdvanceRequest> findByEmployeeId(long employeeId, Pageable pageable);

    Page<AdvanceRequest> findByStatus(AdvanceRequestStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM AdvanceRequest r WHERE r.id = :id")
    Optional<AdvanceRequest> findForUpdate(@Param("id") long id);
}

package com.artisan.cafe.repository;

import com.artisan.cafe.model.ShiftSwapRequest;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ShiftSwapRequestRepository extends JpaRepository<ShiftSwapRequest, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sr FROM ShiftSwapRequest sr WHERE sr.id = :id")
    Optional<ShiftSwapRequest> findForUpdate(long id);
}

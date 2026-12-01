package com.artisan.cafe.repository;

import com.artisan.cafe.model.CafeTable;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CafeTableRepository extends JpaRepository<CafeTable, Long> {

    Optional<CafeTable> findByQrToken(UUID qrToken);
}

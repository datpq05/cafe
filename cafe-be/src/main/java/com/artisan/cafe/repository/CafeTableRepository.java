package com.artisan.cafe.repository;

import com.artisan.cafe.model.CafeTable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CafeTableRepository extends JpaRepository<CafeTable, Long> {
}

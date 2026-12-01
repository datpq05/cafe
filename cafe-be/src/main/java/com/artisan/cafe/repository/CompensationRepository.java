package com.artisan.cafe.repository;

import com.artisan.cafe.model.Compensation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompensationRepository extends JpaRepository<Compensation, Long> {

    List<Compensation> findByEmployeeIdOrderByValidFromDesc(long employeeId);
}

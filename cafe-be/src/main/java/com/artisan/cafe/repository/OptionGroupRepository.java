package com.artisan.cafe.repository;

import com.artisan.cafe.model.OptionGroup;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OptionGroupRepository extends JpaRepository<OptionGroup, Long> {

    List<OptionGroup> findAllByOrderByIdAsc();
}

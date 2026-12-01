package com.artisan.cafe.repository;

import com.artisan.cafe.model.OptionValue;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OptionValueRepository extends JpaRepository<OptionValue, Long> {

    List<OptionValue> findByGroupIdOrderByDisplayOrderAscIdAsc(long groupId);

    List<OptionValue> findAllByOrderByGroupIdAscDisplayOrderAscIdAsc();
}

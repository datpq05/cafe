package com.artisan.cafe.repository;

import com.artisan.cafe.model.Category;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findByActiveTrueOrderByDisplayOrder();

    List<Category> findAllByOrderByDisplayOrderAscIdAsc();
}

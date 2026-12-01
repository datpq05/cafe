package com.artisan.cafe.repository;

import com.artisan.cafe.model.ProductVariant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    List<ProductVariant> findByProductIdOrderByIdAsc(long productId);

    boolean existsByProductIdAndActiveTrue(long productId);
}

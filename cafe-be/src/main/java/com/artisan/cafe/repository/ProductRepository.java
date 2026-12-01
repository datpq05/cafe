package com.artisan.cafe.repository;

import com.artisan.cafe.model.Product;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    /** categoryId = 0 nghĩa là mọi danh mục. */
    @EntityGraph(attributePaths = "category")
    @Query("""
            SELECT p FROM Product p JOIN p.category c
            WHERE p.status <> com.artisan.cafe.common.enums.ProductStatus.INACTIVE AND c.active = true
              AND (:categoryId = 0 OR c.id = :categoryId)
              AND lower(p.name) LIKE :pattern ESCAPE '!'
            ORDER BY c.displayOrder, p.name, p.id""")
    Page<Product> findForMenu(@Param("categoryId") long categoryId, @Param("pattern") String pattern, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "category")
    Page<Product> findAll(Specification<Product> spec, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    Optional<Product> findWithCategoryById(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> findForUpdate(@Param("id") long id);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE products SET name = name WHERE id = :id", nativeQuery = true)
    int touch(@Param("id") long id);

    boolean existsBySku(String sku);
}

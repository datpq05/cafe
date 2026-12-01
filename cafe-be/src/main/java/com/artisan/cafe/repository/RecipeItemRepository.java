package com.artisan.cafe.repository;

import com.artisan.cafe.model.RecipeItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecipeItemRepository extends JpaRepository<RecipeItem, Long> {

    List<RecipeItem> findByVariantIdOrderByIdAsc(long variantId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM RecipeItem r WHERE r.variantId = :variantId")
    void deleteByVariantId(@Param("variantId") long variantId);
}

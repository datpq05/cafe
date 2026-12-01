package com.artisan.cafe.repository;

import com.artisan.cafe.model.PurchaseUnit;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseUnitRepository extends JpaRepository<PurchaseUnit, Long> {

    List<PurchaseUnit> findByIngredientIdOrderByFactorAscIdAsc(long ingredientId);

    List<PurchaseUnit> findByIngredientIdInOrderByIngredientIdAscFactorAscIdAsc(List<Long> ingredientIds);
}

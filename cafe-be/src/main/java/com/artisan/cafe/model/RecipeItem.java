package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.RecipeAppliesTo;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "recipe_items")
public class RecipeItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long variantId;
    private long ingredientId;
    private BigDecimal quantity;
    @Enumerated(EnumType.STRING)
    private RecipeAppliesTo appliesTo = RecipeAppliesTo.ALL;
}

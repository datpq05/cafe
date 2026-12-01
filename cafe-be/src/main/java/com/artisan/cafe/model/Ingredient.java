package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.IngredientKind;
import com.artisan.cafe.common.enums.IngredientUnit;
import jakarta.persistence.Column;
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
import org.hibernate.annotations.DynamicUpdate;

/** on_hand, stock_value, last_unit_cost do database quản lý qua apply_stock(). */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "ingredients")
public class Ingredient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String name;
    @Enumerated(EnumType.STRING)
    private IngredientKind kind;
    @Enumerated(EnumType.STRING)
    private IngredientUnit unit;
    @Column(insertable = false, updatable = false)
    private BigDecimal onHand = BigDecimal.ZERO;
    @Column(insertable = false, updatable = false)
    private long stockValue;
    @Column(insertable = false, updatable = false)
    private BigDecimal lastUnitCost = BigDecimal.ZERO;
    private BigDecimal minStock = BigDecimal.ZERO;
    private BigDecimal wasteLimitPercent = BigDecimal.ZERO;
    @Column(name = "is_active")
    private boolean active = true;
}

package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.PromotionKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** used_count, created_at, updated_at do database quản lý. */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "promotions")
public class Promotion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String name;
    @Enumerated(EnumType.STRING)
    private PromotionKind kind;
    private Long value;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> rule = new LinkedHashMap<>();
    private Long maxDiscount;
    private long minOrder;
    private Long minTierId;
    private boolean forDineIn = true;
    private boolean forTakeaway = true;
    private boolean stackable;
    private OffsetDateTime startsAt;
    private OffsetDateTime endsAt;
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "int[]")
    private Integer[] weekdays;
    private LocalTime timeFrom;
    private LocalTime timeTo;
    private Integer usageLimit;
    private Integer perCustomerLimit;
    @Column(insertable = false, updatable = false)
    private int usedCount;
    @Column(name = "is_active")
    private boolean active = true;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime updatedAt;
}

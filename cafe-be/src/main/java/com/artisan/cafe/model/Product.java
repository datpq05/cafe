package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.ProductStatus;
import com.artisan.cafe.common.enums.Station;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Formula;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;
    private String sku;
    private String name;
    private String description;
    private String imageUrl;
    private Integer calories;
    private String badge;
    @Enumerated(EnumType.STRING)
    private Station station = Station.BAR;
    @Enumerated(EnumType.STRING)
    private ProductStatus status = ProductStatus.ACTIVE;
    private boolean sellDineIn = true;
    private boolean sellTakeaway = true;
    private boolean autoSoldOut = true;
    // Dùng LocalTime trực tiếp qua JDBC để giữ độ chính xác microsecond của PostgreSQL.
    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    private LocalTime availableFrom;
    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    private LocalTime availableTo;
    @Formula("product_sale_window_open(available_from, available_to, (now() at time zone 'Asia/Ho_Chi_Minh')::time)")
    private boolean saleWindowOpen;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime updatedAt;
    @OneToMany(mappedBy = "product")
    @OrderBy("price")
    private List<ProductVariant> variants = new ArrayList<>();
}

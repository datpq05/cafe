package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.KitchenStatus;
import jakarta.persistence.CascadeType;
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
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

/** Tên, giá, quầy và trạng thái đầu do trigger điền khi thêm món. */
@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", updatable = false)
    private Order order;
    @Column(updatable = false)
    private Long variantId;
    @Column(insertable = false, updatable = false)
    private String productName;
    @Column(insertable = false, updatable = false)
    private String variantName;
    @Column(insertable = false, updatable = false)
    private String station;
    private int quantity;
    @Column(insertable = false, updatable = false)
    private long basePrice;
    @Column(insertable = false, updatable = false)
    private long optionsPrice;
    @Column(insertable = false, updatable = false)
    private long lineTotal;
    @Column(insertable = false, updatable = false)
    private Long costAmount;
    @Enumerated(EnumType.STRING)
    @Column(insertable = false)
    private KitchenStatus kitchenStatus;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime deductedAt;
    private String note;
    private String cancelReason;
    private Long cancelApprovedBy;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderItemOption> options = new ArrayList<>();
}

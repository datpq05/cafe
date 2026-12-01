package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.DiscountKind;
import com.artisan.cafe.model.OrderDiscount;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderDiscountRepository extends JpaRepository<OrderDiscount, Long> {

    List<OrderDiscount> findByOrderIdOrderByIdAsc(long orderId);

    boolean existsByOrderIdAndKind(long orderId, DiscountKind kind);

    long deleteByOrderIdAndKind(long orderId, DiscountKind kind);
}

package com.artisan.cafe.repository;

import com.artisan.cafe.model.OrderItem;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    @EntityGraph(attributePaths = "options")
    @Query("SELECT i FROM OrderItem i WHERE i.order.id = :orderId ORDER BY i.id")
    List<OrderItem> findByOrder(@Param("orderId") long orderId);
}

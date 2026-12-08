package com.restaurant.repository;

import com.restaurant.domain.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    Optional<OrderItem> findByOrderOrderIDAndMenuItemItemID(Long orderId, Long itemId);
    boolean existsByMenuItemItemID(Long itemId);

    @Query("select coalesce(sum(item.unitPrice * item.quantity), 0) from OrderItem item where item.order.orderID = :orderId")
    BigDecimal calculateTotalForOrder(@Param("orderId") Long orderId);
}

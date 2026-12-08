package com.restaurant.repository;
import com.restaurant.domain.Order;
import com.restaurant.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
public interface OrderRepository extends JpaRepository<Order, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderID = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);
    List<Order> findByStatusInOrderByCreatedAtAsc(Collection<OrderStatus> statuses);
    List<Order> findAllByOrderByCreatedAtDesc();
    List<Order> findByStatusOrderByCreatedAtAsc(OrderStatus status);
    Optional<Order> findByOrderIDAndTrackingCode(Long orderId, String trackingCode);
}

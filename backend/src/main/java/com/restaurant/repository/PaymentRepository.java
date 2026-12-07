package com.restaurant.repository;
import com.restaurant.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByOrderOrderID(Long orderId);
    boolean existsByOrderOrderID(Long orderId);
}

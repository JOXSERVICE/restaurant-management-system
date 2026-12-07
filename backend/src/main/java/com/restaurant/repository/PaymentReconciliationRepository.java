package com.restaurant.repository;

import com.restaurant.domain.PaymentReconciliation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentReconciliationRepository extends JpaRepository<PaymentReconciliation, Long> {}

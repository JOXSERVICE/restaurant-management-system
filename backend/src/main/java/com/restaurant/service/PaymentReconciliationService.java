package com.restaurant.service;

import com.restaurant.domain.PaymentReconciliation;
import com.restaurant.repository.PaymentReconciliationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentReconciliationService {
    private final PaymentReconciliationRepository reconciliationRepository;

    public PaymentReconciliationService(PaymentReconciliationRepository reconciliationRepository) {
        this.reconciliationRepository = reconciliationRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long orderId, String gatewayReference, String failureReason) {
        reconciliationRepository.save(new PaymentReconciliation(orderId, gatewayReference, failureReason));
    }
}
